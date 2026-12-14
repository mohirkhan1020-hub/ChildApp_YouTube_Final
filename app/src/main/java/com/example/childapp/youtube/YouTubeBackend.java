package com.example.childapp.youtube;

import android.annotation.SuppressLint;
import android.app.DownloadManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.childapp.youtube.YouTubeModels.*;

import org.json.JSONArray;
import org.json.JSONObject;
import org.schabi.newpipe.extractor.Image;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.ListExtractor;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler;
import org.schabi.newpipe.extractor.search.SearchInfo;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.SubtitlesStream;
import org.schabi.newpipe.extractor.stream.VideoStream;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;
import okhttp3.RequestBody;

public final class YouTubeBackend {

    private static volatile boolean initialized = false;

    public interface DownloadProgressListener {
        void onProgress(@Nullable String statusText, float fraction);
    }

    public interface OnDownloadDoneListener {
        void onDone(String fileName);
    }

    public interface OnDownloadErrorListener {
        void onError(String message);
    }

    private YouTubeBackend() {}

    public static void init() {
        if (!initialized) {
            synchronized (YouTubeBackend.class) {
                if (!initialized) {
                    NewPipe.init(OkHttpDownloader.getInstance());
                    initialized = true;
                }
            }
        }
    }

    @Nullable
    public static String extractYouTubeVideoId(@Nullable String url) {
        if (TextUtils.isEmpty(url)) return null;
        Uri uri = Uri.parse(url.trim());
        String host = uri.getHost() != null ? uri.getHost().toLowerCase(Locale.ROOT) : "";
        if (!host.contains("youtube.com") && !host.contains("youtu.be")) return null;

        if (host.contains("youtu.be")) {
            List<String> segs = uri.getPathSegments();
            if (!segs.isEmpty() && !TextUtils.isEmpty(segs.get(0))) return segs.get(0);
            return null;
        }
        String v = uri.getQueryParameter("v");
        if (!TextUtils.isEmpty(v)) return v;

        List<String> segs = uri.getPathSegments();
        if (segs.size() >= 2 && ("shorts".equals(segs.get(0)) || "embed".equals(segs.get(0)) || "live".equals(segs.get(0)))) {
            if (!TextUtils.isEmpty(segs.get(1))) return segs.get(1);
        }
        return null;
    }

    public static List<String> fetchSearchSuggestions(String query) {
        try {
            init();
            List<String> raw = ServiceList.YouTube.getSuggestionExtractor().suggestionList(query);
            return raw.size() > 8 ? raw.subList(0, 8) : raw;
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    public static FeedPageResult fetchHomeFeed(String category, List<VideoItem> history, int refreshCount) throws Exception {
        init();
        StreamingService yt = ServiceList.YouTube;

        List<String> pool = new ArrayList<>();
        if ("For You".equals(category)) {
            if (history != null) {
                for (int i = 0; i < Math.min(6, history.size()); i++) {
                    String ch = history.get(i).channelName;
                    if (!TextUtils.isEmpty(ch) && !"YouTube".equals(ch)) {
                        String topic = ch + " latest";
                        if (!pool.contains(topic)) pool.add(topic);
                    }
                }
            }
            pool.addAll(Arrays.asList(
                    "latest music video hits 2026",
                    "bangla new natok song 2026",
                    "hindi bollywood romantic songs",
                    "trending tech gadgets review 2026",
                    "world viral videos today",
                    "arabic music trends 2026",
                    "comedy entertainment full video"
            ));
        } else if ("Music".equals(category)) {
            pool.addAll(Arrays.asList(
                    "new hindi bollywood hits 2026",
                    "bangla new music video 2026",
                    "top english pop songs 2026",
                    "lofi chill beats mix",
                    "coke studio bangla hits"
            ));
        } else if ("Bangla".equals(category)) {
            pool.addAll(Arrays.asList(
                    "bangla new natok 2026",
                    "bangla song official video 2026",
                    "bangla tech review podcast",
                    "bangla comedy drama full"
            ));
        } else if ("Gaming".equals(category)) {
            pool.addAll(Arrays.asList(
                    "pubg mobile bgmi gameplay 2026",
                    "free fire tournament highlights",
                    "gta 5 pc gaming 4k",
                    "valorant esports highlights"
            ));
        } else if ("Tech".equals(category)) {
            pool.addAll(Arrays.asList(
                    "smartphone review 2026",
                    "android tips tricks apps 2026",
                    "ai technology news explained",
                    "pc build laptop review 2026"
            ));
        } else if ("News".equals(category)) {
            pool.addAll(Arrays.asList(
                    "bangladesh latest news today",
                    "world breaking news today",
                    "middle east news live update"
            ));
        } else if ("Sports".equals(category)) {
            pool.addAll(Arrays.asList(
                    "football match highlights 2026",
                    "cricket match highlights today",
                    "champions league goals highlights"
            ));
        } else {
            pool.add("trending videos 2026");
        }

        String selectedQuery = pool.get(Math.abs(refreshCount) % pool.size());
        SearchQueryHandler handler = yt.getSearchQHFactory().fromQuery(selectedQuery, Collections.singletonList("videos"), "");
        SearchInfo info = SearchInfo.getInfo(yt, handler);
        List<VideoItem> mainItems = extractStreamItems(info.getRelatedItems());

        if ("For You".equals(category) && history != null && !history.isEmpty() && refreshCount > 0) {
            VideoItem rand = history.get(new Random().nextInt(history.size()));
            if (!TextUtils.isEmpty(rand.channelName) && !"YouTube".equals(rand.channelName)) {
                try {
                    SearchQueryHandler h2 = yt.getSearchQHFactory().fromQuery(rand.channelName, Collections.singletonList("videos"), "");
                    SearchInfo info2 = SearchInfo.getInfo(yt, h2);
                    List<VideoItem> combined = new ArrayList<>(mainItems);
                    combined.addAll(extractStreamItems(info2.getRelatedItems()));
                    mainItems = deduplicate(combined);
                    Collections.shuffle(mainItems);
                } catch (Exception ignored) {}
            } else {
                Collections.shuffle(mainItems);
            }
        }

        return new FeedPageResult(mainItems, handler, info.getNextPage());
    }

    public static FeedPageResult searchVideosPage(String query) throws Exception {
        init();
        StreamingService yt = ServiceList.YouTube;
        SearchQueryHandler handler = yt.getSearchQHFactory().fromQuery(query, Collections.singletonList("videos"), "");
        SearchInfo info = SearchInfo.getInfo(yt, handler);
        return new FeedPageResult(extractStreamItems(info.getRelatedItems()), handler, info.getNextPage());
    }

    public static FeedPageResult loadMorePage(SearchQueryHandler handler, Page page) throws Exception {
        init();
        ListExtractor.InfoItemsPage<InfoItem> more = SearchInfo.getMoreItems(ServiceList.YouTube, handler, page);
        return new FeedPageResult(extractStreamItems(more.getItems()), handler, more.getNextPage());
    }

    public static StreamBundle loadStreamBundle(String videoId) throws Exception {
        init();
        String watchUrl = "https://www.youtube.com/watch?v=" + videoId;
        StreamInfo info = StreamInfo.getInfo(ServiceList.YouTube, watchUrl);

        AudioStream bestAudio = null;
        for (AudioStream as : info.getAudioStreams()) {
            if (as.isUrl() && (bestAudio == null || as.getAverageBitrate() > bestAudio.getAverageBitrate())) {
                bestAudio = as;
            }
        }

        AudioStream strictM4aAudio = null;
        for (AudioStream as : info.getAudioStreams()) {
            if (as.isUrl() && as.getFormat() == org.schabi.newpipe.extractor.MediaFormat.M4A) {
                if (strictM4aAudio == null || as.getAverageBitrate() > strictM4aAudio.getAverageBitrate()) {
                    strictM4aAudio = as;
                }
            }
        }

        List<VideoStream> mp4Streams = new ArrayList<>();
        for (VideoStream vs : info.getVideoOnlyStreams()) {
            if (vs.isUrl() && vs.getFormat() == org.schabi.newpipe.extractor.MediaFormat.MPEG_4 && parseHeight(vs.getResolution()) <= 1080) {
                mp4Streams.add(vs);
            }
        }
        Collections.sort(mp4Streams, (a, b) -> {
            int cmp = Integer.compare(parseHeight(b.getResolution()), parseHeight(a.getResolution()));
            if (cmp != 0) return cmp;
            return Boolean.compare(isH264Codec(b.getCodec()), isH264Codec(a.getCodec()));
        });
        VideoStream hdMp4 = null;
        for (VideoStream vs : mp4Streams) {
            if (isH264Codec(vs.getCodec())) {
                hdMp4 = vs;
                break;
            }
        }
        if (hdMp4 == null && !mp4Streams.isEmpty()) hdMp4 = mp4Streams.get(0);

        List<QualityOption> options = new ArrayList<>();
        if (bestAudio != null) {
            List<VideoStream> sorted = new ArrayList<>();
            for (VideoStream vs : info.getVideoOnlyStreams()) {
                if (vs.isUrl()) sorted.add(vs);
            }
            Collections.sort(sorted, (a, b) -> {
                int cmp = Integer.compare(parseHeight(b.getResolution()), parseHeight(a.getResolution()));
                if (cmp != 0) return cmp;
                return Integer.compare(codecPriorityScore(b.getCodec(), b.getFormat()), codecPriorityScore(a.getCodec(), a.getFormat()));
            });
            Set<Integer> seenHeights = new HashSet<>();
            for (VideoStream vs : sorted) {
                int h = parseHeight(vs.getResolution());
                if (h > 0 && seenHeights.add(h)) {
                    options.add(new QualityOption(h + "p", h, vs.getContent(), bestAudio.getContent(), false));
                }
            }
        }

        List<VideoStream> muxed = new ArrayList<>();
        for (VideoStream ms : info.getVideoStreams()) {
            if (ms.isUrl()) muxed.add(ms);
        }
        Collections.sort(muxed, (a, b) -> Integer.compare(parseHeight(b.getResolution()), parseHeight(a.getResolution())));
        for (VideoStream ms : muxed) {
            int h = parseHeight(ms.getResolution());
            String label = h > 0 ? (h + "p (Muxed)") : ms.getResolution();
            options.add(new QualityOption(label, h, ms.getContent(), null, false));
        }

        if (!TextUtils.isEmpty(info.getHlsUrl())) {
            options.add(new QualityOption("Auto (HLS)", 0, info.getHlsUrl(), null, true));
        }

        List<SubtitleOption> subs = new ArrayList<>();
        Set<String> seenLangs = new HashSet<>();
        for (SubtitlesStream ss : info.getSubtitles()) {
            if (ss.getFormat() == org.schabi.newpipe.extractor.MediaFormat.VTT && seenLangs.add(ss.getDisplayLanguageName())) {
                subs.add(new SubtitleOption(ss.getDisplayLanguageName(), ss.getContent()));
            }
        }

        List<VideoItem> related = extractStreamItems(info.getRelatedItems());
        String thumb = bestThumbnailUrl(info.getThumbnails());
        String avatar = info.getUploaderAvatars().isEmpty() ? null : info.getUploaderAvatars().get(0).getUrl();
        String channelName = !TextUtils.isEmpty(info.getUploaderName()) ? info.getUploaderName() : "YouTube";
        String cleanDate = formatUploadDate(info.getTextualUploadDate());

        List<String> metaParts = new ArrayList<>();
        if (info.getViewCount() > 0) metaParts.add(formatCount(info.getViewCount()) + " views");
        if (!TextUtils.isEmpty(cleanDate)) metaParts.add(cleanDate);
        String viewsText = TextUtils.join("  •  ", metaParts);

        VideoItem historyItem = new VideoItem(
                videoId, watchUrl, info.getName(), channelName, thumb, avatar,
                info.getDuration(), info.getViewCount(), cleanDate, 0L
        );

        String bestMuxedUrl = !muxed.isEmpty() ? muxed.get(0).getContent() : null;
        String bestAudioM4aUrl = strictM4aAudio != null ? strictM4aAudio.getContent() : (bestAudio != null ? bestAudio.getContent() : null);

        String descText = info.getDescription() != null ? info.getDescription().content() : "";

        return new StreamBundle(
                info.getName(),
                channelName,
                avatar,
                viewsText,
                descText != null ? descText : "",
                info.getDuration(),
                options,
                bestAudio != null ? bestAudio.getContent() : null,
                subs,
                related,
                (strictM4aAudio != null && hdMp4 != null) ? hdMp4.getContent() : null,
                hdMp4 != null ? hdMp4.getResolution() : "HD",
                bestMuxedUrl,
                bestAudioM4aUrl,
                historyItem
        );
    }

    private static List<VideoItem> extractStreamItems(List<? extends InfoItem> items) {
        List<VideoItem> list = new ArrayList<>();
        if (items == null) return list;
        for (InfoItem item : items) {
            if (item instanceof StreamInfoItem) {
                StreamInfoItem s = (StreamInfoItem) item;
                String id = extractYouTubeVideoId(s.getUrl());
                if (TextUtils.isEmpty(id)) id = s.getUrl();
                String thumb = bestThumbnailUrl(s.getThumbnails());
                String avatar = s.getUploaderAvatars().isEmpty() ? null : s.getUploaderAvatars().get(0).getUrl();
                list.add(new VideoItem(
                        id,
                        s.getUrl(),
                        s.getName(),
                        !TextUtils.isEmpty(s.getUploaderName()) ? s.getUploaderName() : "YouTube",
                        thumb,
                        avatar,
                        s.getDuration(),
                        s.getViewCount(),
                        formatUploadDate(s.getTextualUploadDate()),
                        0L
                ));
            }
        }
        return deduplicate(list);
    }

    private static List<VideoItem> deduplicate(List<VideoItem> items) {
        Map<String, VideoItem> map = new LinkedHashMap<>();
        for (VideoItem v : items) {
            if (!map.containsKey(v.id)) {
                map.put(v.id, v);
            }
        }
        return new ArrayList<>(map.values());
    }

    private static String bestThumbnailUrl(List<Image> thumbs) {
        if (thumbs == null || thumbs.isEmpty()) return "";
        Image best = thumbs.get(0);
        for (Image img : thumbs) {
            if (img.getHeight() > best.getHeight()) best = img;
        }
        return best.getUrl() != null ? best.getUrl() : "";
    }

    private static boolean isH264Codec(@Nullable String codec) {
        if (codec == null) return false;
        String c = codec.toLowerCase(Locale.ROOT);
        return c.contains("avc") || c.contains("h264");
    }

    private static int codecPriorityScore(@Nullable String codec, @Nullable org.schabi.newpipe.extractor.MediaFormat fmt) {
        String c = codec != null ? codec.toLowerCase(Locale.ROOT) : "";
        if (c.contains("avc") || c.contains("h264")) return 4;
        if (fmt == org.schabi.newpipe.extractor.MediaFormat.MPEG_4 && !c.contains("av01")) return 3;
        if (c.contains("vp9") || c.contains("vp09")) return 2;
        if (c.contains("av01") || c.contains("av1")) return 0;
        return 1;
    }

    @Nullable
    public static String formatUploadDate(@Nullable String raw) {
        if (TextUtils.isEmpty(raw)) return null;
        String trimmed = raw.trim();
        try {
            LocalDate date;
            if (trimmed.contains("T")) {
                date = OffsetDateTime.parse(trimmed).toLocalDate();
            } else if (trimmed.matches("\\d{4}-\\d{2}-\\d{2}")) {
                date = LocalDate.parse(trimmed);
            } else {
                return trimmed;
            }
            long days = Math.max(0L, ChronoUnit.DAYS.between(date, LocalDate.now()));
            if (days == 0L) return "Today";
            if (days == 1L) return "1 day ago";
            if (days < 7L) return days + " days ago";
            if (days < 30L) {
                long w = days / 7;
                return w == 1L ? "1 week ago" : (w + " weeks ago");
            }
            if (days < 365L) {
                long m = days / 30;
                return m == 1L ? "1 month ago" : (m + " months ago");
            }
            long y = days / 365;
            return y == 1L ? "1 year ago" : (y + " years ago");
        } catch (Exception e) {
            return trimmed;
        }
    }

    public static List<SponsorSegment> fetchSponsorSegments(String videoId) {
        List<SponsorSegment> list = new ArrayList<>();
        try {
            String apiUrl = "https://sponsor.ajay.app/api/skipSegments?videoID=" + videoId
                    + "&categories=%5B%22sponsor%22,%22selfpromo%22,%22interaction%22,%22intro%22,%22outro%22%5D";
            okhttp3.Request req = new okhttp3.Request.Builder().url(apiUrl).build();
            try (okhttp3.Response res = VpnResilientNetwork.getSharedClient().newCall(req).execute()) {
                if (res.isSuccessful() && res.body() != null) {
                    JSONArray arr = new JSONArray(res.body().string());
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject obj = arr.getJSONObject(i);
                        JSONArray seg = obj.getJSONArray("segment");
                        long startMs = (long) (seg.getDouble(0) * 1000.0);
                        long endMs = (long) (seg.getDouble(1) * 1000.0);
                        String cat = obj.optString("category", "sponsor");
                        if (endMs > startMs + 500) {
                            list.add(new SponsorSegment(startMs, endMs, cat));
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        return list;
    }

    @Nullable
    public static String[] fetchDislikeStats(String videoId) {
        try {
            String url = "https://returnyoutubedislikeapi.com/votes?videoId=" + videoId;
            okhttp3.Request req = new okhttp3.Request.Builder().url(url).build();
            try (okhttp3.Response res = VpnResilientNetwork.getSharedClient().newCall(req).execute()) {
                if (res.isSuccessful() && res.body() != null) {
                    JSONObject obj = new JSONObject(res.body().string());
                    String likes = formatCount(obj.optLong("likes", 0));
                    String dislikes = formatCount(obj.optLong("dislikes", 0));
                    return new String[]{likes, dislikes};
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    public static List<SubtitleCue> fetchAndParseVtt(String url) {
        try {
            okhttp3.Request req = new okhttp3.Request.Builder().url(url).build();
            try (okhttp3.Response res = VpnResilientNetwork.getSharedClient().newCall(req).execute()) {
                if (res.isSuccessful() && res.body() != null) {
                    return parseVtt(res.body().string());
                }
            }
        } catch (Exception ignored) {}
        return Collections.emptyList();
    }

    private static List<SubtitleCue> parseVtt(String vttText) {
        List<SubtitleCue> cues = new ArrayList<>();
        String normalized = vttText.replace("\r\n", "\n");
        String[] blocks = normalized.split("\n\n");
        for (String block : blocks) {
            String[] rawLines = block.split("\n");
            List<String> lines = new ArrayList<>();
            for (String l : rawLines) {
                if (!l.trim().isEmpty()) {
                    lines.add(l);
                }
            }
            int timeIdx = -1;
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).contains("-->")) {
                    timeIdx = i;
                    break;
                }
            }
            if (timeIdx == -1) continue;
            String[] parts = lines.get(timeIdx).split("-->");
            if (parts.length < 2) continue;
            long startMs = parseVttTime(parts[0].trim());
            String endRaw = parts[1].trim().split(" ")[0];
            long endMs = parseVttTime(endRaw);
            StringBuilder sb = new StringBuilder();
            for (int i = timeIdx + 1; i < lines.size(); i++) {
                if (sb.length() > 0) sb.append("\n");
                sb.append(lines.get(i).replaceAll("<[^>]*>", "").trim());
            }
            String text = sb.toString().trim();
            if (endMs > startMs && !text.isEmpty()) {
                cues.add(new SubtitleCue(startMs, endMs, text));
            }
        }
        return cues;
    }

    private static long parseVttTime(String t) {
        String clean = t.replace(",", ".").trim();
        String[] parts = clean.split(":");
        try {
            if (parts.length == 3) {
                long h = Long.parseLong(parts[0]);
                long m = Long.parseLong(parts[1]);
                long s = (long) (Double.parseDouble(parts[2]) * 1000.0);
                return (h * 3600 + m * 60) * 1000 + s;
            } else if (parts.length == 2) {
                long m = Long.parseLong(parts[0]);
                long s = (long) (Double.parseDouble(parts[1]) * 1000.0);
                return (m * 60) * 1000 + s;
            }
        } catch (Exception ignored) {}
        return 0L;
    }

    @SuppressLint("WakelockTimeout")
    public static void downloadAndMuxHdMp4(
            Context context,
            String videoUrl,
            String audioUrl,
            String title,
            DownloadProgressListener progressListener,
            OnDownloadDoneListener doneListener,
            OnDownloadErrorListener errorListener
    ) {
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = pm != null
                ? pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "YouTube:HdDownload")
                : null;
        if (wakeLock != null) wakeLock.acquire(15 * 60 * 1000L);

        File tempV = new File(context.getCacheDir(), "dl_v_" + System.currentTimeMillis() + ".mp4");
        File tempA = new File(context.getCacheDir(), "dl_a_" + System.currentTimeMillis() + ".m4a");
        File tempOut = new File(context.getCacheDir(), "dl_out_" + System.currentTimeMillis() + ".mp4");
        try {
            progressListener.onProgress("Downloading HD Video...", 0.03f);
            downloadChunkedWithRetry(videoUrl, tempV, "Downloading Video", (msg, p) ->
                    progressListener.onProgress(msg, p * 0.60f));

            progressListener.onProgress("Downloading Audio...", 0.62f);
            downloadChunkedWithRetry(audioUrl, tempA, "Downloading Audio", (msg, p) ->
                    progressListener.onProgress(msg, 0.60f + p * 0.25f));

            progressListener.onProgress("Merging HD MP4...", 0.90f);
            muxVideoAndAudio(tempV.getAbsolutePath(), tempA.getAbsolutePath(), tempOut.getAbsolutePath());

            String safeName = title.replaceAll("[^a-zA-Z0-9._ -]", "_");
            if (safeName.length() > 50) safeName = safeName.substring(0, 50);
            String finalName = safeName + "_HD_" + System.currentTimeMillis() + ".mp4";
            saveFileToDownloads(context, tempOut, finalName, "video/mp4");

            progressListener.onProgress(null, 1f);
            doneListener.onDone(finalName);
        } catch (Exception e) {
            progressListener.onProgress(null, 0f);
            errorListener.onError(e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Download failed");
        } finally {
            tempV.delete();
            tempA.delete();
            tempOut.delete();
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        }
    }

    private static long probeTotalLength(String urlStr) throws IOException {
        okhttp3.Request probeReq = new okhttp3.Request.Builder()
                .url(urlStr)
                .header("Range", "bytes=0-0")
                .build();
        try (okhttp3.Response res = VpnResilientNetwork.getSharedClient().newCall(probeReq).execute()) {
            String contentRange = res.header("Content-Range");
            if (!TextUtils.isEmpty(contentRange) && contentRange.contains("/")) {
                String totalStr = contentRange.substring(contentRange.indexOf('/') + 1).trim();
                try {
                    long total = Long.parseLong(totalStr);
                    if (total > 0) return total;
                } catch (NumberFormatException ignored) {}
            }
            if (res.body() != null && res.body().contentLength() > 0) {
                return res.body().contentLength();
            }
            return -1L;
        }
    }

    private static void downloadChunkedWithRetry(String urlStr, File dest, String label,
                                                 DownloadProgressListener listener) throws Exception {
        long totalBytes = probeTotalLength(urlStr);
        long chunkSize = 2L * 1024L * 1024L;
        OkHttpClient client = VpnResilientNetwork.getSharedClient();

        if (totalBytes <= 0L) {
            int attempt = 0;
            while (true) {
                try {
                    okhttp3.Request req = new okhttp3.Request.Builder().url(urlStr).build();
                    try (okhttp3.Response res = client.newCall(req).execute()) {
                        if (!res.isSuccessful() || res.body() == null) throw new IOException("HTTP " + res.code());
                        try (InputStream in = res.body().byteStream();
                             FileOutputStream out = new FileOutputStream(dest, false)) {
                            byte[] buf = new byte[16384];
                            int r;
                            while ((r = in.read(buf)) != -1) out.write(buf, 0, r);
                        }
                    }
                    return;
                } catch (IOException e) {
                    attempt++;
                    if (attempt >= 5) throw e;
                    Thread.sleep(600L * attempt);
                }
            }
        }

        try (FileOutputStream out = new FileOutputStream(dest, false)) {
            long offset = 0L;
            byte[] buf = new byte[16384];
            int lastPct = -1;

            while (offset < totalBytes) {
                long end = Math.min(offset + chunkSize - 1, totalBytes - 1);
                int attempt = 0;
                boolean chunkDone = false;

                while (!chunkDone) {
                    try {
                        okhttp3.Request req = new okhttp3.Request.Builder()
                                .url(urlStr)
                                .header("Range", "bytes=" + offset + "-" + end)
                                .header("Connection", "close")
                                .build();
                        try (okhttp3.Response res = client.newCall(req).execute()) {
                            if ((!res.isSuccessful() && res.code() != 206) || res.body() == null) {
                                throw new IOException("HTTP " + res.code());
                            }
                            try (InputStream stream = res.body().byteStream()) {
                                int r;
                                while ((r = stream.read(buf)) != -1) {
                                    out.write(buf, 0, r);
                                    offset += r;
                                    int pct = (int) ((offset * 100L) / totalBytes);
                                    if (pct != lastPct && pct % 3 == 0) {
                                        lastPct = pct;
                                        listener.onProgress(label + ": " + pct + "%", (float) offset / (float) totalBytes);
                                    }
                                }
                            }
                            chunkDone = true;
                        }
                    } catch (IOException e) {
                        attempt++;
                        if (attempt >= 6) throw e;
                        Thread.sleep(650L * attempt);
                    }
                }
            }
        }
    }

    @SuppressLint("WrongConstant")
    private static void muxVideoAndAudio(String videoPath, String audioPath, String outPath) throws IOException {
        MediaMuxer muxer = new MediaMuxer(outPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        MediaExtractor vExt = new MediaExtractor();
        vExt.setDataSource(videoPath);
        MediaExtractor aExt = new MediaExtractor();
        aExt.setDataSource(audioPath);

        int vOutTrack = -1;
        for (int i = 0; i < vExt.getTrackCount(); i++) {
            MediaFormat fmt = vExt.getTrackFormat(i);
            String mime = fmt.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("video/")) {
                vExt.selectTrack(i);
                vOutTrack = muxer.addTrack(fmt);
                break;
            }
        }

        int aOutTrack = -1;
        for (int i = 0; i < aExt.getTrackCount(); i++) {
            MediaFormat fmt = aExt.getTrackFormat(i);
            String mime = fmt.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) {
                aExt.selectTrack(i);
                aOutTrack = muxer.addTrack(fmt);
                break;
            }
        }

        muxer.start();
        ByteBuffer buffer = ByteBuffer.allocate(1024 * 1024);
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

        if (vOutTrack != -1) {
            while (true) {
                int size = vExt.readSampleData(buffer, 0);
                if (size < 0) break;
                info.offset = 0;
                info.size = size;
                info.presentationTimeUs = vExt.getSampleTime();
                info.flags = vExt.getSampleFlags();
                muxer.writeSampleData(vOutTrack, buffer, info);
                vExt.advance();
            }
        }

        if (aOutTrack != -1) {
            while (true) {
                int size = aExt.readSampleData(buffer, 0);
                if (size < 0) break;
                info.offset = 0;
                info.size = size;
                info.presentationTimeUs = aExt.getSampleTime();
                info.flags = aExt.getSampleFlags();
                muxer.writeSampleData(aOutTrack, buffer, info);
                aExt.advance();
            }
        }

        muxer.stop();
        muxer.release();
        vExt.release();
        aExt.release();
    }

    private static void saveFileToDownloads(Context context, File source, String fileName, String mimeType) throws IOException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
            values.put(MediaStore.Downloads.MIME_TYPE, mimeType);
            values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            values.put(MediaStore.Downloads.IS_PENDING, 1);

            ContentResolver resolver = context.getContentResolver();
            Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) return;
            try (OutputStream out = resolver.openOutputStream(uri);
                 FileInputStream in = new FileInputStream(source)) {
                if (out != null) {
                    byte[] buf = new byte[16384];
                    int r;
                    while ((r = in.read(buf)) != -1) out.write(buf, 0, r);
                }
            }
            values.clear();
            values.put(MediaStore.Downloads.IS_PENDING, 0);
            resolver.update(uri, values, null, null);
        } else {
            @SuppressWarnings("deprecation")
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            dir.mkdirs();
            File dest = new File(dir, fileName);
            try (FileInputStream in = new FileInputStream(source);
                 FileOutputStream out = new FileOutputStream(dest)) {
                byte[] buf = new byte[16384];
                int r;
                while ((r = in.read(buf)) != -1) out.write(buf, 0, r);
            }
        }
    }

    public static String startSystemDownload(Context context, String url, String title, String ext) {
        String safeName = title.replaceAll("[^a-zA-Z0-9._ -]", "_");
        if (safeName.length() > 50) safeName = safeName.substring(0, 50);
        String fileName = safeName + "_" + System.currentTimeMillis() + "." + ext;
        DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url))
                .addRequestHeader("User-Agent", VpnResilientNetwork.USER_AGENT)
                .setTitle(title)
                .setDescription("Downloading " + ext + "...")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
        DownloadManager dm = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
        if (dm != null) dm.enqueue(req);
        return fileName;
    }

    private static int parseHeight(@Nullable String resolution) {
        if (TextUtils.isEmpty(resolution)) return 0;
        Matcher m = Pattern.compile("(\\d+)").matcher(resolution);
        if (m.find() && m.group(1) != null) {
            try { return Integer.parseInt(m.group(1)); } catch (NumberFormatException ignored) {}
        }
        return 0;
    }

    public static String formatCount(long n) {
        if (n >= 1_000_000L) return String.format(Locale.US, "%.1fM", n / 1_000_000.0);
        if (n >= 1_000L) return String.format(Locale.US, "%.1fK", n / 1_000.0);
        return String.valueOf(n);
    }

    public static String formatDuration(long sec) {
        if (sec <= 0) return "LIVE";
        long h = sec / 3600;
        long m = (sec % 3600) / 60;
        long s = sec % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        return String.format(Locale.US, "%d:%02d", m, s);
    }

    public static final class OkHttpDownloader extends Downloader {
        private static volatile OkHttpDownloader instance;

        private OkHttpDownloader() {}

        public static OkHttpDownloader getInstance() {
            if (instance == null) {
                synchronized (OkHttpDownloader.class) {
                    if (instance == null) instance = new OkHttpDownloader();
                }
            }
            return instance;
        }

        @Override
        public Response execute(@NonNull Request request) throws IOException, ReCaptchaException {
            byte[] rawData = request.dataToSend();
            RequestBody body = null;
            if (rawData != null) {
                body = RequestBody.create(rawData);
            } else if ("POST".equalsIgnoreCase(request.httpMethod())) {
                body = RequestBody.create(new byte[0]);
            }

            okhttp3.Request.Builder builder = new okhttp3.Request.Builder()
                    .method(request.httpMethod(), body)
                    .url(request.url());

            for (Map.Entry<String, List<String>> entry : request.headers().entrySet()) {
                String name = entry.getKey();
                builder.removeHeader(name);
                for (String value : entry.getValue()) {
                    builder.addHeader(name, value);
                }
            }

            if (request.headers().get("User-Agent") == null || request.headers().get("User-Agent").isEmpty()) {
                builder.header("User-Agent", VpnResilientNetwork.USER_AGENT);
            }

            try (okhttp3.Response okResponse = VpnResilientNetwork.getSharedClient().newCall(builder.build()).execute()) {
                if (okResponse.code() == 429) {
                    throw new ReCaptchaException("reCaptcha Challenge requested", request.url());
                }
                String responseBody = okResponse.body() != null ? okResponse.body().string() : null;
                String latestUrl = okResponse.request().url().toString();
                return new Response(
                        okResponse.code(),
                        okResponse.message(),
                        okResponse.headers().toMultimap(),
                        responseBody,
                        latestUrl
                );
            }
        }
    }
}
