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

import com.example.childapp.youtube.YouTubeModels.FeedPageResult;
import com.example.childapp.youtube.YouTubeModels.SponsorSegment;
import com.example.childapp.youtube.YouTubeModels.StreamBundle;
import com.example.childapp.youtube.YouTubeModels.SubtitleCue;
import com.example.childapp.youtube.YouTubeModels.VideoItem;

import org.json.JSONArray;
import org.schabi.newpipe.extractor.ListExtractor;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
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
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.Cache;
import okhttp3.Dns;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public final class YouTubeBackend {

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

    public static void init() {
        if (appContextRef != null) {
            ensureInitialized(appContextRef);
        }
    }

    public static void init(@NonNull Context context) {
        ensureInitialized(context);
    }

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

    public static String extractYouTubeVideoId(@Nullable String urlOrId) {
        if (TextUtils.isEmpty(urlOrId)) return "";
        String s = urlOrId.trim();
        Matcher m = Pattern.compile("(?:v=|youtu\\.be/|shorts/|embed/)([A-Za-z0-9_-]{6,})").matcher(s);
        if (m.find() && m.group(1) != null) {
            return m.group(1);
        }
        return s;
    }

    private static VideoItem createVideoItemFlexible(
            String id, String title, String uploader, String url,
            String thumb, long dur, long views, String upDate
    ) {
        try {
            for (Constructor<?> ctor : VideoItem.class.getDeclaredConstructors()) {
                ctor.setAccessible(true);
                Class<?>[] p = ctor.getParameterTypes();
                if (p.length == 8 && p[0] == String.class && p[5] == long.class && p[6] == long.class && p[7] == String.class) {
                    return (VideoItem) ctor.newInstance(id, title, uploader, url, thumb, dur, views, upDate);
                }
                if (p.length == 10) {
                    return (VideoItem) ctor.newInstance(id, title, uploader, "", url, thumb, dur, views, upDate, 0L);
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static FeedPageResult createFeedPageResultFlexible(
            List<VideoItem> items, @Nullable Page nextPage, @Nullable SearchQueryHandler qh
    ) {
        try {
            for (Constructor<?> ctor : FeedPageResult.class.getDeclaredConstructors()) {
                ctor.setAccessible(true);
                Class<?>[] p = ctor.getParameterTypes();
                if (p.length == 3) {
                    Object a1 = (p[1] == Page.class) ? nextPage : qh;
                    Object a2 = (p[2] == Page.class) ? nextPage : qh;
                    if (p[1] == p[2]) {
                        a1 = nextPage;
                        a2 = qh;
                    }
                    return (FeedPageResult) ctor.newInstance(items, a1, a2);
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static StreamBundle createStreamBundleFlexible(
            String id, String title, String uploader, String videoUrl,
            String audioUrl, String bestMuxedUrl, String bestAudioM4aUrl,
            String description, List<SubtitlesStream> rawSubs
    ) {
        try {
            for (Constructor<?> ctor : StreamBundle.class.getDeclaredConstructors()) {
                ctor.setAccessible(true);
                Class<?>[] p = ctor.getParameterTypes();
                Object[] args = new Object[p.length];
                for (int i = 0; i < p.length; i++) {
                    if (p[i] == String.class) {
                        if (i == 0) args[i] = id;
                        else if (i == 1) args[i] = title;
                        else if (i == 2) args[i] = uploader;
                        else if (i == 3) args[i] = videoUrl;
                        else if (i == 4) args[i] = audioUrl;
                        else if (i == 5) args[i] = bestMuxedUrl;
                        else if (i == 6) args[i] = bestAudioM4aUrl;
                        else args[i] = description;
                    } else if (List.class.isAssignableFrom(p[i])) {
                        args[i] = rawSubs != null ? rawSubs : Collections.emptyList();
                    } else if (p[i] == long.class) {
                        args[i] = 0L;
                    } else if (p[i] == boolean.class) {
                        args[i] = false;
                    }
                }
                return (StreamBundle) ctor.newInstance(args);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    @Nullable
    private static VideoItem mapStreamItem(StreamInfoItem item) {
        String url = item.getUrl() != null ? item.getUrl() : "";
        String id = extractYouTubeVideoId(url);
        if (TextUtils.isEmpty(id)) id = url;
        String title = item.getName() != null ? item.getName() : "YouTube Video";
        String uploader = item.getUploaderName() != null ? item.getUploaderName() : "";
        String thumb = (!item.getThumbnails().isEmpty() && item.getThumbnails().get(0).getUrl() != null)
                ? item.getThumbnails().get(0).getUrl() : "";
        long dur = Math.max(0L, item.getDuration());
        long views = Math.max(0L, item.getViewCount());
        String upDate = "";
        try {
            if (item.getUploadDate() != null && item.getUploadDate().date() != null) {
                upDate = item.getUploadDate().date().toString();
            }
        } catch (Throwable ignored) {}
        return createVideoItemFlexible(id, title, uploader, url, thumb, dur, views, upDate);
    }

    public static FeedPageResult fetchHomeFeed(@Nullable String category, @Nullable List<VideoItem> history, int pageIdx)
            throws IOException, ExtractionException {
        if (appContextRef != null) ensureInitialized(appContextRef);
        if (!TextUtils.isEmpty(category) && !"Trending".equalsIgnoreCase(category) && !"Home".equalsIgnoreCase(category)) {
            return searchVideosPage(category);
        }
        StreamingService yt = ServiceList.YouTube;
        org.schabi.newpipe.extractor.kiosk.KioskExtractor<?> extractor =
                yt.getKioskList().getDefaultKioskExtractor(null);
        extractor.fetchPage();
        ListExtractor.InfoItemsPage<?> rawPage = extractor.getInitialPage();
        List<VideoItem> out = new ArrayList<>();
        for (Object obj : rawPage.getItems()) {
            if (obj instanceof StreamInfoItem) {
                VideoItem vi = mapStreamItem((StreamInfoItem) obj);
                if (vi != null) out.add(vi);
            }
        }
        return createFeedPageResultFlexible(out, rawPage.getNextPage(), null);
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
                VideoItem vi = mapStreamItem((StreamInfoItem) obj);
                if (vi != null) out.add(vi);
            }
        }
        return createFeedPageResultFlexible(out, rawPage.getNextPage(), sqh);
    }

    public static FeedPageResult loadMorePage(@Nullable SearchQueryHandler qh, @Nullable Page nextPage)
            throws IOException, ExtractionException {
        if (nextPage == null) {
            return createFeedPageResultFlexible(Collections.emptyList(), null, qh);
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
                    VideoItem vi = mapStreamItem((StreamInfoItem) obj);
                    if (vi != null) out.add(vi);
                }
            }
            next = more.getNextPage();
        } else {
            org.schabi.newpipe.extractor.kiosk.KioskExtractor<?> extractor =
                    yt.getKioskList().getDefaultKioskExtractor(null);
            ListExtractor.InfoItemsPage<?> more = extractor.getPage(nextPage);
            for (Object obj : more.getItems()) {
                if (obj instanceof StreamInfoItem) {
                    VideoItem vi = mapStreamItem((StreamInfoItem) obj);
                    if (vi != null) out.add(vi);
                }
            }
            next = more.getNextPage();
        }
        return createFeedPageResultFlexible(out, next, qh);
    }

    public static List<String> fetchSearchSuggestions(@NonNull String query) {
        List<String> suggestions = new ArrayList<>();
        if (TextUtils.isEmpty(query)) return suggestions;
        try {
            OkHttpClient client = sharedClient != null ? sharedClient
                    : new OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS).build();
            String encoded = Uri.encode(query.trim());
            String url = "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&q=" + encoded;
            Request req = new Request.Builder().url(url).build();
            try (Response resp = client.newCall(req).execute()) {
                if (resp.isSuccessful() && resp.body() != null) {
                    String body = resp.body().string();
                    JSONArray root = new JSONArray(body);
                    if (root.length() > 1 && root.get(1) instanceof JSONArray) {
                        JSONArray arr = root.getJSONArray(1);
                        for (int i = 0; i < arr.length() && i < 8; i++) {
                            String s = arr.optString(i, "");
                            if (!TextUtils.isEmpty(s)) suggestions.add(s);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return suggestions;
    }

    public static StreamInfo getStreamInfo(@NonNull Context context, @NonNull String videoUrl)
            throws IOException, ExtractionException {
        ensureInitialized(context);
        return StreamInfo.getInfo(ServiceList.YouTube, videoUrl);
    }

    @Nullable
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

        List<SubtitlesStream> rawSubs = info.getSubtitles() != null ? info.getSubtitles() : Collections.emptyList();
        String title = info.getName() != null ? info.getName() : "YouTube Video";
        String uploader = info.getUploaderName() != null ? info.getUploaderName() : "";

        return createStreamBundleFlexible(
                extractYouTubeVideoId(url),
                title,
                uploader,
                bestVideo,
                bestAudio,
                bestMuxed,
                bestAudio,
                extractDescription(info),
                rawSubs
        );
    }

    public static List<SponsorSegment> fetchSponsorSegments(@NonNull String videoId) {
        return Collections.emptyList();
    }

    public static String[] fetchDislikeStats(@NonNull String videoId) {
        return new String[]{"N/A", "0"};
    }

    public static List<SubtitleCue> fetchAndParseVtt(@Nullable Object captionSource) {
        List<SubtitleCue> cues = new ArrayList<>();
        String captionUrl = null;
        if (captionSource instanceof String) {
            captionUrl = (String) captionSource;
        } else if (captionSource != null) {
            for (String fn : new String[]{"url", "captionUrl", "uri"}) {
                try {
                    Field f = captionSource.getClass().getField(fn);
                    Object val = f.get(captionSource);
                    if (val instanceof String && !TextUtils.isEmpty((String) val)) {
                        captionUrl = (String) val;
                        break;
                    }
                } catch (Throwable ignored) {}
            }
        }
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
