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

import org.schabi.newpipe.extractor.ListExtractor;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandlerFactory;
import org.schabi.newpipe.extractor.search.SearchExtractor;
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

    public static final class VideoItem {
        public final String id;
        public final String title;
        public final String uploader;
        public final String url;
        public final String thumbnailUrl;
        public final long durationSec;
        public final long viewCount;
        public final String uploadDate;

        public VideoItem(String id, String title, String uploader, String url,
                         String thumbnailUrl, long durationSec, long viewCount, String uploadDate) {
            this.id = id;
            this.title = title;
            this.uploader = uploader;
            this.url = url;
            this.thumbnailUrl = thumbnailUrl;
            this.durationSec = durationSec;
            this.viewCount = viewCount;
            this.uploadDate = uploadDate;
        }
    }

    public static final class FeedPageResult {
        public final List<VideoItem> items;
        @Nullable
        public final Page nextPage;
        @Nullable
        public final SearchQueryHandler queryHandler;

        public FeedPageResult(List<VideoItem> items, @Nullable Page nextPage, @Nullable SearchQueryHandler queryHandler) {
            this.items = items;
            this.nextPage = nextPage;
            this.queryHandler = queryHandler;
        }
    }

    public static final class CaptionTrack {
        public final String languageTag;
        public final String url;

        public CaptionTrack(String languageTag, String url) {
            this.languageTag = languageTag;
            this.url = url;
        }
    }

    public static final class SubtitleCue {
        public final long startMs;
        public final long endMs;
        public final String text;

        public SubtitleCue(long startMs, long endMs, String text) {
            this.startMs = startMs;
            this.endMs = endMs;
            this.text = text;
        }
    }

    public static final class SponsorSegment {
        public final long startMs;
        public final long endMs;
        public final String category;

        public SponsorSegment(long startMs, long endMs, String category) {
            this.startMs = startMs;
            this.endMs = endMs;
            this.category = category;
        }
    }

    public static final class StreamBundle {
        public final String id;
        public final String title;
        public final String uploader;
        public final String videoUrl;
        public final String audioUrl;
        public final String bestMuxedUrl;
        public final String bestAudioM4aUrl;
        public final String description;
        public final List<CaptionTrack> captionTracks;

        public StreamBundle(String id, String title, String uploader, String videoUrl,
                            String audioUrl, String bestMuxedUrl, String bestAudioM4aUrl,
                            String description, List<CaptionTrack> captionTracks) {
            this.id = id;
            this.title = title;
            this.uploader = uploader;
            this.videoUrl = videoUrl;
            this.audioUrl = audioUrl;
            this.bestMuxedUrl = bestMuxedUrl;
            this.bestAudioM4aUrl = bestAudioM4aUrl;
            this.description = description;
            this.captionTracks = captionTracks;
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
    private static volatile Context appContextRef;
    private static final ExecutorService PRELOAD_EXECUTOR = Executors.newFixedThreadPool(2);

    private YouTubeBackend() {}

    public static synchronized OkHttpClient getHttpClient(@NonNull Context context) {
        appContextRef = context.getApplicationContext();
        if (sharedClient != null) return sharedClient;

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
            File cacheDir = new File(appContextRef.getCacheDir(), "yt_okhttp_cache");
            if (!cacheDir.exists()) cacheDir.mkdirs();
            builder.cache(new Cache(cacheDir, 25L * 1024L * 1024L));
        } catch (Throwable ignored) {}

        sharedClient = builder.build();
        return sharedClient;
    }

    public static synchronized void ensureInitialized(@NonNull Context context) {
        appContextRef = context.getApplicationContext();
        if (initialized) return;
        final OkHttpClient client = getHttpClient(appContextRef);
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
                            resp.request().url().toString()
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

    private static VideoItem mapStreamItem(StreamInfoItem item) {
        String url = item.getUrl() != null ? item.getUrl() : "";
        String id = extractVideoId(url);
        if (TextUtils.isEmpty(id)) id = url;
        String title = item.getName() != null ? item.getName() : "YouTube Video";
        String uploader = item.getUploaderName() != null ? item.getUploaderName() : "";
        String thumb = (!item.getThumbnails().isEmpty() && item.getThumbnails().get(0).getUrl() != null)
                ? item.getThumbnails().get(0).getUrl() : "";
        long dur = Math.max(0L, item.getDuration());
        long views = Math.max(0L, item.getViewCount());
        String upDate = item.getUploadDate() != null ? item.getUploadDate().infoText() : "";
        return new VideoItem(id, title, uploader, url, thumb, dur, views, upDate);
    }

    public static String extractVideoId(@Nullable String urlOrId) {
        if (TextUtils.isEmpty(urlOrId)) return "";
        String s = urlOrId.trim();
        int vIdx = s.indexOf("v=");
        if (vIdx >= 0) {
            String sub = s.substring(vIdx + 2);
            int amp = sub.indexOf('&');
            return amp >= 0 ? sub.substring(0, amp) : sub;
        }
        int beIdx = s.indexOf("youtu.be/");
        if (beIdx >= 0) {
            String sub = s.substring(beIdx + 9);
            int q = sub.indexOf('?');
            return q >= 0 ? sub.substring(0, q) : sub;
        }
        return s;
    }

    public static FeedPageResult getTrendingFeedPage(@NonNull Context context) throws IOException, ExtractionException {
        ensureInitialized(context);
        StreamingService yt = ServiceList.YouTube;
        ListLinkHandler lh = yt.getKioskList().getDefaultKioskExtractor(null).getLinkHandler();
        org.schabi.newpipe.extractor.kiosk.KioskExtractor<?> extractor =
                yt.getKioskList().getDefaultKioskExtractor(lh.getUrl());
        extractor.fetchPage();
        ListExtractor.InfoItemsPage<StreamInfoItem> page = extractor.getInitialPage();
        List<VideoItem> out = new ArrayList<>();
        for (StreamInfoItem item : page.getItems()) {
            out.add(mapStreamItem(item));
        }
        return new FeedPageResult(out, page.getNextPage(), null);
    }

    public static FeedPageResult searchVideosPage(@NonNull String query) throws IOException, ExtractionException {
        if (appContextRef != null) ensureInitialized(appContextRef);
        StreamingService yt = ServiceList.YouTube;
        SearchQueryHandlerFactory sf = yt.getSearchQHFactory();
        SearchQueryHandler sqh = sf.fromQuery(query);
        SearchExtractor extractor = yt.getSearchExtractor(sqh);
        extractor.fetchPage();
        ListExtractor.InfoItemsPage<?> rawPage = extractor.getInitialPage();
        List<VideoItem> out = new ArrayList<>();
        for (Object obj : rawPage.getItems()) {
            if (obj instanceof StreamInfoItem) {
                out.add(mapStreamItem((StreamInfoItem) obj));
            }
        }
        return new FeedPageResult(out, rawPage.getNextPage(), sqh);
    }

    public static FeedPageResult loadMorePage(@Nullable SearchQueryHandler qh, @Nullable Page nextPage)
            throws IOException, ExtractionException {
        if (nextPage == null) {
            return new FeedPageResult(Collections.emptyList(), null, qh);
        }
        if (appContextRef != null) ensureInitialized(appContextRef);
        StreamingService yt = ServiceList.YouTube;
        List<VideoItem> out = new ArrayList<>();
        Page next = null;
        if (qh != null) {
            SearchExtractor extractor = yt.getSearchExtractor(qh);
            ListExtractor.InfoItemsPage<?> more = extractor.getPage(nextPage);
            for (Object obj : more.getItems()) {
                if (obj instanceof StreamInfoItem) {
                    out.add(mapStreamItem((StreamInfoItem) obj));
                }
            }
            next = more.getNextPage();
        } else {
            org.schabi.newpipe.extractor.kiosk.KioskExtractor<?> extractor =
                    yt.getKioskList().getDefaultKioskExtractor(null);
            ListExtractor.InfoItemsPage<StreamInfoItem> more = extractor.getPage(nextPage);
            for (StreamInfoItem item : more.getItems()) {
                out.add(mapStreamItem(item));
            }
            next = more.getNextPage();
        }
        return new FeedPageResult(out, next, qh);
    }

    public static StreamInfo getStreamInfo(@NonNull Context context, @NonNull String videoUrl)
            throws IOException, ExtractionException {
        ensureInitialized(context);
        return StreamInfo.getInfo(ServiceList.YouTube, videoUrl);
    }

    public static StreamBundle loadStreamBundle(@NonNull String videoIdOrUrl) throws IOException, ExtractionException {
        if (appContextRef == null) {
            throw new IOException("Context not initialized");
        }
        ensureInitialized(appContextRef);
        String url = videoIdOrUrl.startsWith("http")
                ? videoIdOrUrl
                : "https://www.youtube.com/watch?v=" + videoIdOrUrl;
        StreamInfo info = StreamInfo.getInfo(ServiceList.YouTube, url);

        String bestVideo = "";
        String bestMuxed = "";
        if (info.getVideoStreams() != null) {
            for (VideoStream vs : info.getVideoStreams()) {
                if (!TextUtils.isEmpty(vs.getContent())) {
                    if (TextUtils.isEmpty(bestVideo)) bestVideo = vs.getContent();
                    if (!vs.isVideoOnly()) bestMuxed = vs.getContent();
                }
            }
        }
        if (TextUtils.isEmpty(bestVideo)) bestVideo = url;
        if (TextUtils.isEmpty(bestMuxed)) bestMuxed = bestVideo;

        String bestAudio = "";
        if (info.getAudioStreams() != null) {
            for (AudioStream as : info.getAudioStreams()) {
                if (!TextUtils.isEmpty(as.getContent())) {
                    bestAudio = as.getContent();
                    break;
                }
            }
        }
        if (TextUtils.isEmpty(bestAudio)) bestAudio = bestVideo;

        List<CaptionTrack> tracks = new ArrayList<>();
        if (info.getSubtitles() != null) {
            for (SubtitlesStream sub : info.getSubtitles()) {
                if (!TextUtils.isEmpty(sub.getContent())) {
                    tracks.add(new CaptionTrack(sub.getLanguageTag(), sub.getContent()));
                }
            }
        }

        String title = info.getName() != null ? info.getName() : "YouTube Video";
        String uploader = info.getUploaderName() != null ? info.getUploaderName() : "";
        return new StreamBundle(
                extractVideoId(url),
                title,
                uploader,
                bestVideo,
                bestAudio,
                bestMuxed,
                bestAudio,
                extractDescription(info),
                tracks
        );
    }

    public static List<SponsorSegment> fetchSponsorSegments(@NonNull String videoId) {
        return Collections.emptyList();
    }

    public static String[] fetchDislikeStats(@NonNull String videoId) {
        return new String[]{"N/A", "0"};
    }

    public static List<SubtitleCue> fetchAndParseVtt(@Nullable String captionUrl) {
        List<SubtitleCue> cues = new ArrayList<>();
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
                                cues.add(new SubtitleCue(start, end, txt.toString().trim()));
                                txt.setLength(0);
                            }
                            String[] parts = trimmed.split("-->");
                            if (parts.length >= 2) {
                                start = parseVttTimeMs(parts[0].trim());
                                end = parseVttTimeMs(parts[1].trim().split("\\s+")[0]);
                            }
                        } else if (TextUtils.isEmpty(trimmed)) {
                            if (start >= 0 && txt.length() > 0) {
                                cues.add(new SubtitleCue(start, end, txt.toString().trim()));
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
                        cues.add(new SubtitleCue(start, end, txt.toString().trim()));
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