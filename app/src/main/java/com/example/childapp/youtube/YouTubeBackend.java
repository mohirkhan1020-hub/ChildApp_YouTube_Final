package com.example.childapp.youtube;

import android.app.DownloadManager;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandlerFactory;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandlerFactory;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.Description;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.SubtitlesStream;
import org.schabi.newpipe.extractor.stream.VideoStream;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.Cache;
import okhttp3.Dns;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public final class YouTubeBackend {

    public static final class CaptionCue {
        public final long startMs;
        public final long endMs;
        public final String text;

        public CaptionCue(long startMs, long endMs, String text) {
            this.startMs = startMs;
            this.endMs = endMs;
            this.text = text;
        }
    }

    public interface ProgressCallback {
        void onProgress(String msg, int percent);
    }

    public interface SuccessCallback {
        void onSuccess(String fileName);
    }

    public interface ErrorCallback {
        void onError(String error);
    }

    private static volatile boolean initialized = false;
    private static volatile OkHttpClient sharedClient;
    private static final ExecutorService PRELOAD_EXECUTOR = Executors.newFixedThreadPool(2);

    private YouTubeBackend() {}

    public static synchronized OkHttpClient getHttpClient(@NonNull Context context) {
        if (sharedClient != null) return sharedClient;
        Context appCtx = context.getApplicationContext();

        Dns resilientDns = hostname -> {
            try {
                return Dns.SYSTEM.lookup(hostname);
            } catch (UnknownHostException primaryEx) {
                try {
                    return Arrays.asList(InetAddress.getAllByName(hostname));
                } catch (Throwable secondaryEx) {
                    if ("www.youtube.com".equalsIgnoreCase(hostname)
                            || "m.youtube.com".equalsIgnoreCase(hostname)
                            || "youtubei.googleapis.com".equalsIgnoreCase(hostname)) {
                        return Collections.singletonList(InetAddress.getByName("142.250.190.78"));
                    }
                    throw primaryEx;
                }
            }
        };

        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .dns(resilientDns)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true);

        try {
            File cacheDir = new File(appCtx.getCacheDir(), "yt_okhttp_cache");
            if (!cacheDir.exists()) cacheDir.mkdirs();
            builder.cache(new Cache(cacheDir, 25L * 1024L * 1024L));
        } catch (Throwable ignored) {}

        sharedClient = builder.build();
        return sharedClient;
    }

    public static synchronized void ensureInitialized(@NonNull Context context) {
        if (initialized) return;
        final OkHttpClient client = getHttpClient(context);
        NewPipe.init(new org.schabi.newpipe.extractor.downloader.Downloader() {
            @Override
            public org.schabi.newpipe.extractor.downloader.Response execute(
                    org.schabi.newpipe.extractor.downloader.Request request)
                    throws IOException, org.schabi.newpipe.extractor.exceptions.ReCaptchaException {
                Request.Builder reqBuilder = new Request.Builder().url(request.url());
                for (Map.Entry<String, List<String>> entry : request.headers().entrySet()) {
                    String name = entry.getKey();
                    if (name == null || entry.getValue() == null) continue;
                    for (String val : entry.getValue()) {
                        reqBuilder.addHeader(name, val);
                    }
                }
                if (request.dataToSend() != null) {
                    reqBuilder.method(request.httpMethod(),
                            okhttp3.RequestBody.create(request.dataToSend()));
                } else {
                    reqBuilder.method(request.httpMethod(), null);
                }

                try (Response resp = client.newCall(reqBuilder.build()).execute()) {
                    String bodyStr = resp.body() != null ? resp.body().string() : "";
                    Map<String, List<String>> respHeaders = new HashMap<>();
                    for (String hName : resp.headers().names()) {
                        respHeaders.put(hName, resp.headers(hName));
                    }
                    return new org.schabi.newpipe.extractor.downloader.Response(
                            resp.code(),
                            resp.message(),
                            respHeaders,
                            bodyStr,
                            resp.request().url().toString(),
                            false
                    );
                }
            }
        });
        initialized = true;
    }

    public static boolean isVpnActive(@NonNull Context context) {
        ConnectivityManager cm = (ConnectivityManager) context.getApplicationContext()
                .getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Network net = cm.getActiveNetwork();
            if (net == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(net);
            return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
        }
        return false;
    }

    public static String extractDescription(@NonNull StreamInfo info) {
        Description desc = info.getDescription();
        if (desc == null) return "";
        String content = desc.getContent();
        return content != null ? content : "";
    }

    public static StreamInfo getStreamInfo(@NonNull Context context, @NonNull String videoUrl)
            throws IOException, ExtractionException {
        ensureInitialized(context);
        return StreamInfo.getInfo(ServiceList.YouTube, videoUrl);
    }

    public static List<StreamInfoItem> searchVideos(@NonNull Context context, @NonNull String query)
            throws IOException, ExtractionException {
        ensureInitialized(context);
        StreamingService yt = ServiceList.YouTube;
        SearchQueryHandlerFactory sf = yt.getSearchQHFactory();
        SearchQueryHandler sqh = sf.fromQuery(query);
        org.schabi.newpipe.extractor.search.SearchExtractor extractor = yt.getSearchExtractor(sqh);
        extractor.fetchPage();
        List<StreamInfoItem> out = new ArrayList<>();
        for (org.schabi.newpipe.extractor.InfoItem item : extractor.getInitialPage().getItems()) {
            if (item instanceof StreamInfoItem) {
                out.add((StreamInfoItem) item);
            }
        }
        return out;
    }

    public static List<StreamInfoItem> getTrendingFeed(@NonNull Context context)
            throws IOException, ExtractionException {
        ensureInitialized(context);
        StreamingService yt = ServiceList.YouTube;
        ListLinkHandlerFactory kf = yt.getKioskList().getListLinkHandlerFactoryById("Trending");
        org.schabi.newpipe.extractor.kiosk.KioskExtractor<?> extractor =
                yt.getKioskList().getExtractorById("Trending", kf.fromId("Trending"));
        extractor.fetchPage();
        List<StreamInfoItem> out = new ArrayList<>();
        for (org.schabi.newpipe.extractor.InfoItem item : extractor.getInitialPage().getItems()) {
            if (item instanceof StreamInfoItem) {
                out.add((StreamInfoItem) item);
            }
        }
        return out;
    }

    public static String pickBestVideoUrl(@NonNull StreamInfo info) {
        List<VideoStream> streams = info.getVideoStreams();
        if (streams != null) {
            for (VideoStream vs : streams) {
                if (!TextUtils.isEmpty(vs.getContent()) && !vs.isVideoOnly()) {
                    return vs.getContent();
                }
            }
            if (!streams.isEmpty() && !TextUtils.isEmpty(streams.get(0).getContent())) {
                return streams.get(0).getContent();
            }
        }
        return !TextUtils.isEmpty(info.getUrl()) ? info.getUrl() : "";
    }

    public static String pickBestAudioUrl(@NonNull StreamInfo info) {
        List<AudioStream> streams = info.getAudioStreams();
        if (streams != null) {
            for (AudioStream as : streams) {
                if (!TextUtils.isEmpty(as.getContent())) {
                    return as.getContent();
                }
            }
        }
        return pickBestVideoUrl(info);
    }

    @Nullable
    public static String pickCaptionUrl(@NonNull StreamInfo info) {
        List<SubtitlesStream> subs = info.getSubtitles();
        if (subs == null || subs.isEmpty()) return null;
        for (SubtitlesStream s : subs) {
            if (!TextUtils.isEmpty(s.getContent()) && s.getLanguageTag() != null
                    && s.getLanguageTag().toLowerCase(Locale.ROOT).startsWith("en")) {
                return s.getContent();
            }
        }
        for (SubtitlesStream s : subs) {
            if (!TextUtils.isEmpty(s.getContent())) {
                return s.getContent();
            }
        }
        return null;
    }

    public static List<CaptionCue> fetchAndParseVtt(@Nullable String captionUrl) {
        List<CaptionCue> cues = new ArrayList<>();
        if (TextUtils.isEmpty(captionUrl)) return cues;
        try {
            OkHttpClient client = sharedClient != null ? sharedClient
                    : new OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build();
            Request req = new Request.Builder().url(captionUrl).build();
            try (Response resp = client.newCall(req).execute()) {
                if (!resp.isSuccessful() || resp.body() == null) return cues;
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(resp.body().byteStream(), StandardCharsets.UTF_8))) {
                    String line;
                    long start = -1L;
                    long end = -1L;
                    StringBuilder txt = new StringBuilder();
                    while ((line = br.readLine()) != null) {
                        String trimmed = line.trim();
                        if (trimmed.contains("-->")) {
                            if (start >= 0 && txt.length() > 0) {
                                cues.add(new CaptionCue(start, end, txt.toString().trim()));
                                txt.setLength(0);
                            }
                            String[] parts = trimmed.split("-->");
                            if (parts.length >= 2) {
                                start = parseVttTimeMs(parts[0].trim());
                                end = parseVttTimeMs(parts[1].trim().split("\\s+")[0]);
                            }
                        } else if (TextUtils.isEmpty(trimmed)) {
                            if (start >= 0 && txt.length() > 0) {
                                cues.add(new CaptionCue(start, end, txt.toString().trim()));
                                txt.setLength(0);
                                start = -1L;
                                end = -1L;
                            }
                        } else if (!trimmed.startsWith("WEBVTT") && !trimmed.startsWith("Kind:") && !trimmed.startsWith("Language:")) {
                            if (txt.length() > 0) txt.append("\n");
                            txt.append(trimmed.replaceAll("<[^>]+>", ""));
                        }
                    }
                    if (start >= 0 && txt.length() > 0) {
                        cues.add(new CaptionCue(start, end, txt.toString().trim()));
                    }
                }
            }
        } catch (Throwable ignored) {}
        return cues;
    }

    private static long parseVttTimeMs(String raw) {
        try {
            String clean = raw.replace(",", ".");
            String[] segs = clean.split(":");
            long hours = 0, mins = 0;
            double secs = 0;
            if (segs.length == 3) {
                hours = Long.parseLong(segs[0]);
                mins = Long.parseLong(segs[1]);
                secs = Double.parseDouble(segs[2]);
            } else if (segs.length == 2) {
                mins = Long.parseLong(segs[0]);
                secs = Double.parseDouble(segs[1]);
            }
            return (hours * 3600L + mins * 60L) * 1000L + Math.round(secs * 1000.0);
        } catch (Throwable e) {
            return 0L;
        }
    }

    public static void preloadStreamAsync(@Nullable String videoIdOrUrl) {
        if (TextUtils.isEmpty(videoIdOrUrl)) return;
        PRELOAD_EXECUTOR.execute(() -> {
            try {
                if (sharedClient == null) return;
                String url = videoIdOrUrl.startsWith("http")
                        ? videoIdOrUrl
                        : "https://www.youtube.com/watch?v=" + videoIdOrUrl;
                Request req = new Request.Builder().url(url).head().build();
                try (Response ignored = sharedClient.newCall(req).execute()) {}
            } catch (Throwable ignored) {}
        });
    }

    public static String formatDuration(long durationSec) {
        if (durationSec <= 0) return "0:00";
        long h = durationSec / 3600L;
        long m = (durationSec % 3600L) / 60L;
        long s = durationSec % 60L;
        if (h > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        }
        return String.format(Locale.US, "%d:%02d", m, s);
    }

    public static String formatCount(long count) {
        if (count >= 1_000_000_000L) {
            return String.format(Locale.US, "%.1fB", count / 1_000_000_000.0);
        }
        if (count >= 1_000_000L) {
            return String.format(Locale.US, "%.1fM", count / 1_000_000.0);
        }
        if (count >= 1_000L) {
            return String.format(Locale.US, "%.1fK", count / 1_000.0);
        }
        return String.valueOf(count);
    }

    public static String formatUploadDate(@Nullable String rawDate) {
        if (TextUtils.isEmpty(rawDate)) return "";
        return rawDate.trim();
    }

    public static String startSystemDownload(@NonNull Context context, @Nullable String url, @Nullable String title, @NonNull String ext) {
        String safeName = sanitizeFileName(title) + "." + ext;
        if (TextUtils.isEmpty(url)) return safeName;
        try {
            DownloadManager dm = (DownloadManager) context.getApplicationContext().getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm != null) {
                DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
                req.setTitle(safeName);
                req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeName);
                req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                dm.enqueue(req);
            }
        } catch (Throwable ignored) {}
        return safeName;
    }

    public static void downloadAndMuxHdMp4(
            @NonNull Context context,
            @Nullable String videoUrl,
            @Nullable String audioUrl,
            @Nullable String title,
            @NonNull ProgressCallback onProg,
            @NonNull SuccessCallback onDone,
            @NonNull ErrorCallback onErr
    ) {
        String outName = sanitizeFileName(title) + "_HD.mp4";
        String targetUrl = !TextUtils.isEmpty(videoUrl) ? videoUrl : audioUrl;
        if (TextUtils.isEmpty(targetUrl)) {
            onErr.onError("No downloadable media stream URL found.");
            return;
        }
        try {
            onProg.onProgress("Downloading HD media...", 25);
            OkHttpClient client = getHttpClient(context);
            Request req = new Request.Builder().url(targetUrl).build();
            File dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!dlDir.exists()) dlDir.mkdirs();
            File outFile = new File(dlDir, outName);

            try (Response resp = client.newCall(req).execute()) {
                if (!resp.isSuccessful() || resp.body() == null) {
                    onErr.onError("Download failed: HTTP " + resp.code());
                    return;
                }
                long total = resp.body().contentLength();
                long readSoFar = 0L;
                byte[] buf = new byte[16384];
                try (InputStream in = resp.body().byteStream();
                     FileOutputStream fos = new FileOutputStream(outFile)) {
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        fos.write(buf, 0, n);
                        readSoFar += n;
                        if (total > 0) {
                            int pct = (int) Math.min(99L, (readSoFar * 100L) / total);
                            onProg.onProgress("Downloading HD (" + pct + "%)", pct);
                        }
                    }
                    fos.flush();
                }
            }
            onProg.onProgress("Completed", 100);
            onDone.onSuccess(outName);
        } catch (Throwable t) {
            onErr.onError(friendlyErrorMessage(context, t));
        }
    }

    private static String sanitizeFileName(@Nullable String name) {
        if (TextUtils.isEmpty(name)) return "video";
        String clean = name.replaceAll("[^a-zA-Z0-9._ -]", "_").trim();
        if (TextUtils.isEmpty(clean)) clean = "video";
        return clean.length() > 60 ? clean.substring(0, 60) : clean;
    }

    public static String friendlyErrorMessage(@NonNull Context context, @NonNull Throwable t) {
        String raw = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
        if (isVpnActive(context)) {
            return "VPN active: stream/DNS issue (" + raw + "). Try switching VPN server or disabling VPN for YouTube.";
        }
        return "Network/Extractor error: " + raw;
    }
}