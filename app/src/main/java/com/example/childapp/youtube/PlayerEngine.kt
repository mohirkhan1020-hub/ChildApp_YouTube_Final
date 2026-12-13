package com.example.childapp.youtube

import com.example.childapp.R
import com.example.childapp.activities.DashboardActivity
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat as AndroidMediaFormat
import android.media.MediaMetadata
import android.media.MediaMuxer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.PowerManager
import android.provider.MediaStore
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class VideoItemUi(
    val id: String,
    val url: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String,
    val avatarUrl: String?,
    val durationSec: Long,
    val viewCount: Long,
    val uploadDate: String?,
    val lastPositionMs: Long = 0L
) {
    val watchedProgress: Float
        get() = if (durationSec > 0 && lastPositionMs > 0) {
            (lastPositionMs.toFloat() / (durationSec * 1000f)).coerceIn(0f, 1f)
        } else 0f
}

data class FeedPageResult(
    val items: List<VideoItemUi>,
    val queryHandler: SearchQueryHandler?,
    val nextPage: Page?
)

data class VideoQualityOption(
    val label: String,
    val height: Int,
    val videoUrl: String,
    val audioUrl: String?,
    val isHls: Boolean = false
)

data class SubtitleOption(
    val label: String,
    val url: String
)

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

data class SponsorSegment(
    val startMs: Long,
    val endMs: Long,
    val category: String
)

data class LoadedStreamBundle(
    val title: String,
    val channelName: String,
    val avatarUrl: String?,
    val viewsText: String,
    val description: String,
    val durationSec: Long,
    val qualities: List<VideoQualityOption>,
    val audioOnlyUrl: String?,
    val subtitles: List<SubtitleOption>,
    val relatedVideos: List<VideoItemUi>,
    val bestHdVideoUrl: String?,
    val bestHdLabel: String,
    val bestMuxedUrl: String?,
    val bestAudioM4aUrl: String?,
    val historyItem: VideoItemUi
)

object YouTubeBackend {

    const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

    @Volatile
    private var isInitialized = false

    val sharedOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(VpnResilientDns)
            .cookieJar(InMemoryCookieJar)
            .retryOnConnectionFailure(true)
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(35, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val orig = chain.request()
                val reqBuilder = orig.newBuilder()
                if (orig.header("User-Agent").isNullOrEmpty()) {
                    reqBuilder.header("User-Agent", USER_AGENT)
                }
                if (orig.header("Accept-Language").isNullOrEmpty()) {
                    reqBuilder.header("Accept-Language", "en-US,en;q=0.9")
                }
                if (orig.header("Origin").isNullOrEmpty()) {
                    reqBuilder.header("Origin", "https://www.youtube.com")
                }
                if (orig.header("Referer").isNullOrEmpty()) {
                    reqBuilder.header("Referer", "https://www.youtube.com/")
                }
                chain.proceed(reqBuilder.build())
            }
            .build()
    }

    private val downloadClient: OkHttpClient
        get() = sharedOkHttpClient

    fun init() {
        if (!isInitialized) {
            synchronized(this) {
                if (!isInitialized) {
                    NewPipe.init(OkHttpDownloader.getInstance())
                    isInitialized = true
                }
            }
        }
    }

    fun extractYouTubeVideoId(url: String): String? {
        val uri = Uri.parse(url.trim())
        val host = uri.host?.lowercase() ?: return null
        if (!host.contains("youtube.com") && !host.contains("youtu.be")) return null
        if (host.contains("youtu.be")) {
            return uri.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }
        }
        uri.getQueryParameter("v")?.takeIf { it.isNotBlank() }?.let { return it }
        val segs = uri.pathSegments
        if (segs.size >= 2 && (segs[0] == "shorts" || segs[0] == "embed" || segs[0] == "live")) {
            return segs[1].takeIf { it.isNotBlank() }
        }
        return null
    }

    fun fetchSearchSuggestions(query: String): List<String> {
        return try {
            init()
            ServiceList.YouTube.suggestionExtractor.suggestionList(query).take(8)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun fetchHomeFeed(
        category: String,
        history: List<VideoItemUi>,
        refreshCount: Int
    ): FeedPageResult {
        init()
        val yt = ServiceList.YouTube

        val queryPool = when (category) {
            "For You" -> {
                val basePool = listOf(
                    "latest music video hits 2026",
                    "bangla new natok song 2026",
                    "hindi bollywood romantic songs",
                    "trending tech gadgets review 2026",
                    "world viral videos today",
                    "arabic music trends 2026",
                    "comedy entertainment full video"
                )
                val historyTopics = history.take(6).mapNotNull { item ->
                    val ch = item.channelName.takeIf { it.isNotBlank() && it != "YouTube" }
                    if (ch != null) "$ch latest" else null
                }.distinct()

                val combined = (historyTopics + basePool).distinct()
                combined[refreshCount % combined.size]
            }
            "Music" -> listOf(
                "new hindi bollywood hits 2026",
                "bangla new music video 2026",
                "top english pop songs 2026",
                "lofi chill beats mix",
                "coke studio bangla hits"
            ).let { it[refreshCount % it.size] }
            "Bangla" -> listOf(
                "bangla new natok 2026",
                "bangla song official video 2026",
                "bangla tech review podcast",
                "bangla comedy drama full"
            ).let { it[refreshCount % it.size] }
            "Gaming" -> listOf(
                "pubg mobile bgmi gameplay 2026",
                "free fire tournament highlights",
                "gta 5 pc gaming 4k",
                "valorant esports highlights"
            ).let { it[refreshCount % it.size] }
            "Tech" -> listOf(
                "smartphone review 2026",
                "android tips tricks apps 2026",
                "ai technology news explained",
                "pc build laptop review 2026"
            ).let { it[refreshCount % it.size] }
            "News" -> listOf(
                "bangladesh latest news today",
                "world breaking news today",
                "middle east news live update"
            ).let { it[refreshCount % it.size] }
            "Sports" -> listOf(
                "football match highlights 2026",
                "cricket match highlights today",
                "champions league goals highlights"
            ).let { it[refreshCount % it.size] }
            else -> "trending videos 2026"
        }

        val handler = yt.searchQHFactory.fromQuery(queryPool, listOf("videos"), "")
        val info = SearchInfo.getInfo(yt, handler)
        val mainItems = info.relatedItems
            .filterIsInstance<StreamInfoItem>()
            .map { it.toUiItem() }
            .distinctBy { it.id }

        // "For You" ফিডে আগের হিস্ট্রির চ্যানেলের সাথে আরেকটি টপিক মিশিয়ে রিয়েল ইউটিউবের মতো ফিল আনা
        val mixedItems = if (category == "For You" && history.isNotEmpty() && refreshCount > 0) {
            val extraSeed = history.random().channelName.takeIf { it.isNotBlank() && it != "YouTube" }
            if (extraSeed != null) {
                val extra = try {
                    val h2 = yt.searchQHFactory.fromQuery(extraSeed, listOf("videos"), "")
                    SearchInfo.getInfo(yt, h2).relatedItems
                        .filterIsInstance<StreamInfoItem>()
                        .map { it.toUiItem() }
                } catch (_: Exception) {
                    emptyList()
                }
                (mainItems + extra).distinctBy { it.id }.shuffled()
            } else {
                mainItems.shuffled()
            }
        } else {
            mainItems
        }

        return FeedPageResult(
            items = mixedItems,
            queryHandler = handler,
            nextPage = info.nextPage
        )
    }

    fun searchVideosPage(query: String): FeedPageResult {
        init()
        val yt = ServiceList.YouTube
        val handler = yt.searchQHFactory.fromQuery(query, listOf("videos"), "")
        val info = SearchInfo.getInfo(yt, handler)
        val items = info.relatedItems
            .filterIsInstance<StreamInfoItem>()
            .map { it.toUiItem() }
            .distinctBy { it.id }
        return FeedPageResult(items, handler, info.nextPage)
    }

    fun loadMorePage(handler: SearchQueryHandler, page: Page): Pair<List<VideoItemUi>, Page?> {
        init()
        val more = SearchInfo.getMoreItems(ServiceList.YouTube, handler, page)
        val items = more.items
            .filterIsInstance<StreamInfoItem>()
            .map { it.toUiItem() }
            .distinctBy { it.id }
        return items to more.nextPage
    }

    fun loadStreamBundle(videoId: String): LoadedStreamBundle {
        init()
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        val info = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)

        val bestAudio: AudioStream? = info.audioStreams
            .filter { it.isUrl }
            .maxByOrNull { it.averageBitrate }

        val strictM4aAudio = info.audioStreams
            .filter { it.isUrl && it.format == MediaFormat.M4A }
            .maxByOrNull { it.averageBitrate }

        val mp4Streams = info.videoOnlyStreams
            .filter { it.isUrl && it.format == MediaFormat.MPEG_4 && parseHeight(it.resolution) <= 1080 }
            .sortedWith(
                compareByDescending<VideoStream> { parseHeight(it.resolution) }
                    .thenByDescending { isH264Codec(it.codec) }
            )

        val hdMp4 = mp4Streams.firstOrNull { isH264Codec(it.codec) } ?: mp4Streams.firstOrNull()

        val options = mutableListOf<VideoQualityOption>()
        if (bestAudio != null) {
            val seenHeights = HashSet<Int>()
            // H.264 (avc1) সবার আগে, তারপর VP9, আর AV1 সবার শেষে — যেন Only-Audio বা কালো স্ক্রিন না হয়
            val sorted = info.videoOnlyStreams
                .filter { it.isUrl }
                .sortedWith(
                    compareByDescending<VideoStream> { parseHeight(it.resolution) }
                        .thenByDescending { codecPriorityScore(it.codec, it.format) }
                )

            for (vs in sorted) {
                val h = parseHeight(vs.resolution)
                if (h > 0 && seenHeights.add(h)) {
                    options.add(VideoQualityOption("${h}p", h, vs.content, bestAudio.content))
                }
            }
        }

        // Muxed স্ট্রিমগুলো (যেগুলোতে ভিডিও+অডিও একসাথে থাকে) সবসময় Fallback হিসেবে রাখা হলো
        for (ms in info.videoStreams.filter { it.isUrl }.sortedByDescending { parseHeight(it.resolution) }) {
            val h = parseHeight(ms.resolution)
            val label = if (h > 0) "${h}p (Muxed)" else ms.resolution
            options.add(VideoQualityOption(label, h, ms.content, null))
        }

        if (!info.hlsUrl.isNullOrEmpty()) {
            options.add(VideoQualityOption("Auto (HLS)", 0, info.hlsUrl, null, isHls = true))
        }

        val subs = info.subtitles
            .filter { it.format == MediaFormat.VTT }
            .distinctBy { it.displayLanguageName }
            .map { SubtitleOption(it.displayLanguageName, it.content) }

        val related = info.relatedItems
            .filterIsInstance<StreamInfoItem>()
            .map { it.toUiItem() }
            .distinctBy { it.id }

        val thumb = info.thumbnails.maxByOrNull { it.height }?.url ?: ""
        val avatar = info.uploaderAvatars.firstOrNull()?.url
        val channelName = info.uploaderName ?: "YouTube"
        val cleanDate = formatUploadDate(info.textualUploadDate)

        val viewsText = buildList {
            if (info.viewCount > 0) add("${formatCount(info.viewCount)} views")
            if (!cleanDate.isNullOrBlank()) add(cleanDate)
        }.joinToString("  •  ")

        val historyItem = VideoItemUi(
            id = videoId,
            url = watchUrl,
            title = info.name,
            channelName = channelName,
            thumbnailUrl = thumb,
            avatarUrl = avatar,
            durationSec = info.duration,
            viewCount = info.viewCount,
            uploadDate = cleanDate
        )

        return LoadedStreamBundle(
            title = info.name,
            channelName = channelName,
            avatarUrl = avatar,
            viewsText = viewsText,
            description = info.description?.content ?: "",
            durationSec = info.duration,
            qualities = options,
            audioOnlyUrl = bestAudio?.content,
            subtitles = subs,
            relatedVideos = related,
            bestHdVideoUrl = if (strictM4aAudio != null) hdMp4?.content else null,
            bestHdLabel = hdMp4?.resolution ?: "HD",
            bestMuxedUrl = info.videoStreams.filter { it.isUrl }.maxByOrNull { parseHeight(it.resolution) }?.content,
            bestAudioM4aUrl = strictM4aAudio?.content ?: bestAudio?.content,
            historyItem = historyItem
        )
    }

    private fun isH264Codec(codec: String?): Boolean {
        val c = codec?.lowercase() ?: return false
        return c.contains("avc") || c.contains("h264")
    }

    private fun codecPriorityScore(codec: String?, format: MediaFormat?): Int {
        val c = codec?.lowercase() ?: ""
        return when {
            c.contains("avc") || c.contains("h264") -> 4
            format == MediaFormat.MPEG_4 && !c.contains("av01") -> 3
            c.contains("vp9") || c.contains("vp09") -> 2
            c.contains("av01") || c.contains("av1") -> 0
            else -> 1
        }
    }

    private fun StreamInfoItem.toUiItem(): VideoItemUi {
        val id = extractYouTubeVideoId(this.url) ?: this.url
        val thumb = this.thumbnails.maxByOrNull { it.height }?.url
            ?: this.thumbnails.firstOrNull()?.url ?: ""
        val avatar = this.uploaderAvatars.firstOrNull()?.url
        return VideoItemUi(
            id = id,
            url = this.url,
            title = this.name,
            channelName = this.uploaderName ?: "YouTube",
            thumbnailUrl = thumb,
            avatarUrl = avatar,
            durationSec = this.duration,
            viewCount = this.viewCount,
            uploadDate = formatUploadDate(this.textualUploadDate)
        )
    }

    fun formatUploadDate(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        // যদি ISO Timestamp হয় (যেমন: 2026-12-01T22:30:02-08:00), সুন্দর করে দিন/মাস হিসাব করে দেখানো
        return try {
            val date = when {
                trimmed.contains("T") -> OffsetDateTime.parse(trimmed).toLocalDate()
                Regex("\\d{4}-\\d{2}-\\d{2}").matches(trimmed) -> LocalDate.parse(trimmed)
                else -> return trimmed
            }
            val days = ChronoUnit.DAYS.between(date, LocalDate.now()).coerceAtLeast(0)
            when {
                days == 0L -> "Today"
                days == 1L -> "1 day ago"
                days < 7L -> "$days days ago"
                days < 30L -> {
                    val w = days / 7
                    if (w == 1L) "1 week ago" else "$w weeks ago"
                }
                days < 365L -> {
                    val m = days / 30
                    if (m == 1L) "1 month ago" else "$m months ago"
                }
                else -> {
                    val y = days / 365
                    if (y == 1L) "1 year ago" else "$y years ago"
                }
            }
        } catch (_: Exception) {
            trimmed
        }
    }

    fun fetchSponsorSegments(videoId: String): List<SponsorSegment> {
        val list = mutableListOf<SponsorSegment>()
        try {
            val apiUrl =
                "https://sponsor.ajay.app/api/skipSegments?videoID=$videoId&categories=%5B%22sponsor%22,%22selfpromo%22,%22interaction%22,%22intro%22,%22outro%22%5D"
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
            }
            if (conn.responseCode == 200) {
                val arr = JSONArray(conn.inputStream.bufferedReader().readText())
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val seg = obj.getJSONArray("segment")
                    val startMs = (seg.getDouble(0) * 1000).toLong()
                    val endMs = (seg.getDouble(1) * 1000).toLong()
                    val cat = obj.optString("category", "sponsor")
                    if (endMs > startMs + 500) list.add(SponsorSegment(startMs, endMs, cat))
                }
            }
            conn.disconnect()
        } catch (_: Exception) {
        }
        return list
    }

    fun fetchDislikeStats(videoId: String): Pair<String, String>? {
        return try {
            val conn = (URL("https://returnyoutubedislikeapi.com/votes?videoId=$videoId").openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
            }
            if (conn.responseCode == 200) {
                val obj = JSONObject(conn.inputStream.bufferedReader().readText())
                val likes = formatCount(obj.optLong("likes", 0))
                val dislikes = formatCount(obj.optLong("dislikes", 0))
                conn.disconnect()
                likes to dislikes
            } else {
                conn.disconnect()
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun fetchAndParseVtt(url: String): List<SubtitleCue> {
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", USER_AGENT)
                connectTimeout = 5000
                readTimeout = 5000
            }
            val result = if (conn.responseCode == 200) {
                parseVtt(conn.inputStream.bufferedReader().readText())
            } else {
                emptyList()
            }
            conn.disconnect()
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseVtt(vttText: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        val blocks = vttText.replace("\r\n", "\n").split("\n\n")
        for (block in blocks) {
            val lines = block.lines().filter { it.isNotBlank() }
            val timeIdx = lines.indexOfFirst { it.contains("-->") }
            if (timeIdx == -1) continue
            val parts = lines[timeIdx].split("-->")
            if (parts.size < 2) continue
            val startMs = parseVttTime(parts[0].trim())
            val endMs = parseVttTime(parts[1].trim().substringBefore(" "))
            val text = lines.drop(timeIdx + 1)
                .joinToString("\n")
                .replace(Regex("<[^>]*>"), "")
                .trim()
            if (endMs > startMs && text.isNotEmpty()) {
                cues.add(SubtitleCue(startMs, endMs, text))
            }
        }
        return cues
    }

    private fun parseVttTime(t: String): Long {
        val clean = t.replace(",", ".").trim()
        val parts = clean.split(":")
        return try {
            when (parts.size) {
                3 -> {
                    val h = parts[0].toLong()
                    val m = parts[1].toLong()
                    val s = (parts[2].toDouble() * 1000).toLong()
                    (h * 3600 + m * 60) * 1000 + s
                }
                2 -> {
                    val m = parts[0].toLong()
                    val s = (parts[1].toDouble() * 1000).toLong()
                    (m * 60) * 1000 + s
                }
                else -> 0L
            }
        } catch (_: Exception) {
            0L
        }
    }

    @SuppressLint("WakelockTimeout")
    fun downloadAndMuxHdMp4(
        context: Context,
        videoUrl: String,
        audioUrl: String,
        title: String,
        onProgress: (String?, Float) -> Unit,
        onDone: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WevloTube:HdDownload")
        wakeLock.acquire(15 * 60 * 1000L)

        val tempV = File(context.cacheDir, "dl_v_${System.currentTimeMillis()}.mp4")
        val tempA = File(context.cacheDir, "dl_a_${System.currentTimeMillis()}.m4a")
        val tempOut = File(context.cacheDir, "dl_out_${System.currentTimeMillis()}.mp4")
        try {
            onProgress("Downloading HD Video...", 0.03f)
            downloadChunkedWithRetry(videoUrl, tempV, "Downloading Video") { msg, p ->
                onProgress(msg, p * 0.60f)
            }

            onProgress("Downloading Audio...", 0.62f)
            downloadChunkedWithRetry(audioUrl, tempA, "Downloading Audio") { msg, p ->
                onProgress(msg, 0.60f + p * 0.25f)
            }

            onProgress("Merging HD MP4...", 0.90f)
            muxVideoAndAudio(tempV.absolutePath, tempA.absolutePath, tempOut.absolutePath)

            val safeName = title.replace(Regex("[^a-zA-Z0-9._ -]"), "_").take(50)
            val finalName = "${safeName}_HD_${System.currentTimeMillis()}.mp4"
            saveFileToDownloads(context, tempOut, finalName, "video/mp4")

            onProgress(null, 1f)
            onDone(finalName)
        } catch (e: Exception) {
            onProgress(null, 0f)
            onError(e.localizedMessage ?: "Download failed")
        } finally {
            tempV.delete()
            tempA.delete()
            tempOut.delete()
            if (wakeLock.isHeld) wakeLock.release()
        }
    }

    private fun probeTotalLength(urlStr: String): Long {
        val probeReq = okhttp3.Request.Builder()
            .url(urlStr)
            .header("User-Agent", USER_AGENT)
            .header("Range", "bytes=0-0")
            .build()
        downloadClient.newCall(probeReq).execute().use { res ->
            val contentRange = res.header("Content-Range")
            if (!contentRange.isNullOrBlank() && contentRange.contains("/")) {
                val total = contentRange.substringAfter("/").trim().toLongOrNull()
                if (total != null && total > 0) return total
            }
            return res.body?.contentLength()?.takeIf { it > 0 } ?: -1L
        }
    }

    private fun downloadChunkedWithRetry(
        urlStr: String,
        dest: File,
        label: String,
        onProgress: (String, Float) -> Unit
    ) {
        val totalBytes = probeTotalLength(urlStr)
        val chunkSize = 2L * 1024L * 1024L // প্রতি চাঙ্ক ২ MB, এতে সার্ভার কানেকশন ড্রপ করে না

        if (totalBytes <= 0L) {
            // ফ্যালব্যাক: যদি সাইজ জানা না যায়
            var attempt = 0
            while (true) {
                try {
                    val req = okhttp3.Request.Builder()
                        .url(urlStr)
                        .header("User-Agent", USER_AGENT)
                        .build()
                    downloadClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) throw IOException("HTTP ${res.code}")
                        val stream = res.body?.byteStream() ?: throw IOException("Empty stream")
                        FileOutputStream(dest, false).use { out ->
                            stream.copyTo(out, 16384)
                        }
                    }
                    return
                } catch (e: IOException) {
                    attempt++
                    if (attempt >= 5) throw e
                    Thread.sleep(600L * attempt)
                }
            }
        }

        FileOutputStream(dest, false).use { out ->
            var offset = 0L
            val buf = ByteArray(16384)
            var lastPct = -1

            while (offset < totalBytes) {
                val end = minOf(offset + chunkSize - 1, totalBytes - 1)
                var attempt = 0
                var chunkDone = false

                while (!chunkDone) {
                    try {
                        val req = okhttp3.Request.Builder()
                            .url(urlStr)
                            .header("User-Agent", USER_AGENT)
                            .header("Range", "bytes=$offset-$end")
                            .header("Connection", "close")
                            .build()

                        downloadClient.newCall(req).execute().use { res ->
                            if (!res.isSuccessful && res.code != 206) {
                                throw IOException("HTTP ${res.code}")
                            }
                            val stream = res.body?.byteStream() ?: throw IOException("Empty body")
                            while (true) {
                                val r = stream.read(buf)
                                if (r == -1) break
                                out.write(buf, 0, r)
                                offset += r
                                val pct = ((offset * 100) / totalBytes).toInt()
                                if (pct != lastPct && pct % 3 == 0) {
                                    lastPct = pct
                                    onProgress("$label: $pct%", offset.toFloat() / totalBytes.toFloat())
                                }
                            }
                            chunkDone = true
                        }
                    } catch (e: IOException) {
                        attempt++
                        if (attempt >= 6) throw e
                        Thread.sleep(650L * attempt)
                    }
                }
            }
        }
    }

    @SuppressLint("WrongConstant")
    private fun muxVideoAndAudio(videoPath: String, audioPath: String, outPath: String) {
        val muxer = MediaMuxer(outPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val vExt = MediaExtractor().apply { setDataSource(videoPath) }
        val aExt = MediaExtractor().apply { setDataSource(audioPath) }

        var vOutTrack = -1
        for (i in 0 until vExt.trackCount) {
            val fmt = vExt.getTrackFormat(i)
            val mime = fmt.getString(AndroidMediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith("video/")) {
                vExt.selectTrack(i)
                vOutTrack = muxer.addTrack(fmt)
                break
            }
        }

        var aOutTrack = -1
        for (i in 0 until aExt.trackCount) {
            val fmt = aExt.getTrackFormat(i)
            val mime = fmt.getString(AndroidMediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith("audio/")) {
                aExt.selectTrack(i)
                aOutTrack = muxer.addTrack(fmt)
                break
            }
        }

        muxer.start()
        val buffer = ByteBuffer.allocate(1024 * 1024)
        val info = MediaCodec.BufferInfo()

        if (vOutTrack != -1) {
            while (true) {
                val size = vExt.readSampleData(buffer, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = vExt.sampleTime
                info.flags = vExt.sampleFlags
                muxer.writeSampleData(vOutTrack, buffer, info)
                vExt.advance()
            }
        }

        if (aOutTrack != -1) {
            while (true) {
                val size = aExt.readSampleData(buffer, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = aExt.sampleTime
                info.flags = aExt.sampleFlags
                muxer.writeSampleData(aOutTrack, buffer, info)
                aExt.advance()
            }
        }

        muxer.stop()
        muxer.release()
        vExt.release()
        aExt.release()
    }

    private fun saveFileToDownloads(context: Context, source: File, fileName: String, mimeType: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(source).use { it.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            dir.mkdirs()
            source.copyTo(File(dir, fileName), overwrite = true)
        }
    }

    fun startSystemDownload(context: Context, url: String, title: String, ext: String): String {
        val safeName = title.replace(Regex("[^a-zA-Z0-9._ -]"), "_").take(50)
        val fileName = "${safeName}_${System.currentTimeMillis()}.$ext"
        val req = DownloadManager.Request(Uri.parse(url))
            .addRequestHeader("User-Agent", USER_AGENT)
            .setTitle(title)
            .setDescription("Downloading $ext...")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
        (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
        return fileName
    }

    private fun parseHeight(resolution: String?): Int {
        if (resolution.isNullOrBlank()) return 0
        return Regex("(\\d+)").find(resolution)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }

    fun formatCount(n: Long): String = when {
        n >= 1_000_000 -> String.format("%.1fM", n / 1_000_000.0)
        n >= 1_000 -> String.format("%.1fK", n / 1_000.0)
        else -> n.toString()
    }

    fun formatDuration(sec: Long): String {
        if (sec <= 0) return "LIVE"
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%d:%02d", m, s)
    }
}

object WatchHistoryStore {
    private const val PREF_NAME = "yt_history_v3"
    private const val KEY_ITEMS = "items"

    fun load(context: Context): List<VideoItemUi> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val arr = try {
            JSONArray(prefs.getString(KEY_ITEMS, "[]"))
        } catch (_: Exception) {
            JSONArray()
        }
        val list = mutableListOf<VideoItemUi>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            list.add(
                VideoItemUi(
                    id = o.getString("id"),
                    url = o.getString("url"),
                    title = o.getString("title"),
                    channelName = o.optString("channel", "YouTube"),
                    thumbnailUrl = o.optString("thumb", ""),
                    avatarUrl = o.optString("avatar", "").takeIf { it.isNotBlank() },
                    durationSec = o.optLong("dur", 0),
                    viewCount = o.optLong("views", 0),
                    uploadDate = o.optString("date", "").takeIf { it.isNotBlank() },
                    lastPositionMs = o.optLong("pos", 0L)
                )
            )
        }
        return list.distinctBy { it.id }
    }

    fun saveList(context: Context, items: List<VideoItemUi>) {
        val arr = JSONArray()
        for (v in items.distinctBy { it.id }.take(50)) {
            arr.put(JSONObject().apply {
                put("id", v.id)
                put("url", v.url)
                put("title", v.title)
                put("channel", v.channelName)
                put("thumb", v.thumbnailUrl)
                put("avatar", v.avatarUrl ?: "")
                put("dur", v.durationSec)
                put("views", v.viewCount)
                put("date", v.uploadDate ?: "")
                put("pos", v.lastPositionMs)
            })
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ITEMS, arr.toString())
            .apply()
    }

    fun getSavedPosition(context: Context, videoId: String): Long {
        return load(context).firstOrNull { it.id == videoId }?.lastPositionMs ?: 0L
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().remove(KEY_ITEMS).apply()
    }
}

class BgPlaybackService : Service() {

    private var mediaSession: MediaSession? = null
    private var servicePlayerListener: Player.Listener? = null
    private val artworkExecutor = Executors.newSingleThreadExecutor()
    private var cachedArtUrl: String? = null
    private var cachedArtBitmap: Bitmap? = null

    companion object {
        const val ACTION_START_OR_UPDATE = "BG_START"
        const val ACTION_TOGGLE = "BG_TOGGLE"
        const val ACTION_NEXT = "BG_NEXT"
        const val ACTION_STOP = "BG_STOP"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_CHANNEL = "extra_channel"
        const val EXTRA_THUMB_URL = "extra_thumb"
        private const val CHANNEL_ID = "bg_playback_channel"
        private const val NOTIF_ID = 202

        var currentTitle: String = "YouTube"
        var currentChannel: String = "YouTube"
        var currentThumbnailUrl: String? = null
        var player: ExoPlayer? = null
        var onCloseFromNotification: (() -> Unit)? = null
        var onNextFromNotification: (() -> Unit)? = null
        var onPlaybackEnded: (() -> Unit)? = null
        var onIsPlayingChanged: ((Boolean) -> Unit)? = null

        @androidx.annotation.OptIn(UnstableApi::class)
        fun ensurePlayer(context: Context): ExoPlayer {
            val existing = player
            if (existing != null) return existing

            val audioAttrs = AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .setUsage(C.USAGE_MEDIA)
                .build()

            val renderersFactory = androidx.media3.exoplayer.DefaultRenderersFactory(context.applicationContext)
                .setEnableDecoderFallback(true)
            val created = ExoPlayer.Builder(context.applicationContext, renderersFactory)
                .setSeekBackIncrementMs(10_000L)
                .setSeekForwardIncrementMs(10_000L)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .setHandleAudioBecomingNoisy(true)
                .setAudioAttributes(audioAttrs, true)
                .build()

            player = created
            return created
        }
    }

    override fun onCreate() {
        super.onCreate()
        val p = ensurePlayer(applicationContext)

        val session = MediaSession(this, "WevloTubeMediaSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    player?.play()
                    refreshNotification()
                }

                override fun onPause() {
                    player?.pause()
                    refreshNotification()
                }

                override fun onSkipToNext() {
                    onNextFromNotification?.invoke()
                }

                override fun onSeekTo(pos: Long) {
                    player?.seekTo(pos)
                    refreshNotification()
                }

                override fun onStop() {
                    stopPlaybackAndService()
                }
            })
            isActive = true
        }
        mediaSession = session

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                onIsPlayingChanged?.invoke(isPlaying)
                refreshNotification()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    refreshNotification()
                } else if (playbackState == Player.STATE_ENDED) {
                    onPlaybackEnded?.invoke()
                }
            }
        }
        servicePlayerListener = listener
        p.addListener(listener)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> {
                val p = player
                if (p != null) {
                    if (p.isPlaying) p.pause() else p.play()
                }
                refreshNotification()
                return START_STICKY
            }
            ACTION_NEXT -> {
                onNextFromNotification?.invoke()
                return START_STICKY
            }
            ACTION_STOP -> {
                stopPlaybackAndService()
                return START_NOT_STICKY
            }
        }
        intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }?.let { currentTitle = it }
        intent?.getStringExtra(EXTRA_CHANNEL)?.takeIf { it.isNotBlank() }?.let { currentChannel = it }
        intent?.getStringExtra(EXTRA_THUMB_URL)?.takeIf { it.isNotBlank() }?.let { url ->
            currentThumbnailUrl = url
            loadArtworkIfNeeded(url)
        }
        refreshNotification()
        return START_STICKY
    }

    private fun loadArtworkIfNeeded(url: String) {
        if (url == cachedArtUrl && cachedArtBitmap != null) return
        artworkExecutor.execute {
            try {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                val bmp = conn.inputStream.use { BitmapFactory.decodeStream(it) }
                conn.disconnect()
                if (bmp != null) {
                    cachedArtUrl = url
                    cachedArtBitmap = bmp
                    refreshNotification()
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun stopPlaybackAndService() {
        player?.stop()
        player?.clearMediaItems()
        onCloseFromNotification?.invoke()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun refreshNotification() {
        val p = player
        val isPlaying = p?.isPlaying == true
        val pos = p?.currentPosition?.coerceAtLeast(0L) ?: 0L
        val dur = p?.duration?.takeIf { it > 0 && it != C.TIME_UNSET } ?: 0L

        val metaBuilder = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, currentTitle)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, currentChannel)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, dur)

        val art = if (cachedArtUrl == currentThumbnailUrl) cachedArtBitmap else null
        if (art != null) {
            metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
            metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ART, art)
        }
        mediaSession?.setMetadata(metaBuilder.build())

        val state = PlaybackState.Builder()
            .setActions(
                PlaybackState.ACTION_PLAY or
                    PlaybackState.ACTION_PAUSE or
                    PlaybackState.ACTION_PLAY_PAUSE or
                    PlaybackState.ACTION_SKIP_TO_NEXT or
                    PlaybackState.ACTION_SEEK_TO or
                    PlaybackState.ACTION_STOP
            )
            .setState(
                if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                pos,
                p?.playbackParameters?.speed ?: 1.0f
            )
            .build()
        mediaSession?.setPlaybackState(state)

        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val openAppIntent = PendingIntent.getActivity(this, 0, Intent(this, DashboardActivity::class.java), piFlags)
        val toggleIntent = PendingIntent.getService(
            this, 1, Intent(this, BgPlaybackService::class.java).apply { action = ACTION_TOGGLE }, piFlags
        )
        val nextIntent = PendingIntent.getService(
            this, 3, Intent(this, BgPlaybackService::class.java).apply { action = ACTION_NEXT }, piFlags
        )
        val stopIntent = PendingIntent.getService(
            this, 2, Intent(this, BgPlaybackService::class.java).apply { action = ACTION_STOP }, piFlags
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Background Audio", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val style = Notification.MediaStyle()
            .setMediaSession(mediaSession?.sessionToken)
            .setShowActionsInCompactView(0, 1)

        @Suppress("DEPRECATION")
        val notificationBuilder = builder
            .setContentTitle(currentTitle)
            .setContentText(currentChannel)
            .setSmallIcon(R.drawable.ic_wevlo_notif)
            .setContentIntent(openAppIntent)
            .setStyle(style)
            .addAction(
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (isPlaying) "Pause" else "Play",
                toggleIntent
            )
            .addAction(android.R.drawable.ic_media_next, "Next", nextIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
            .setOngoing(isPlaying)

        if (art != null) {
            notificationBuilder.setLargeIcon(art)
        }

        val notification = notificationBuilder.build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    override fun onDestroy() {
        servicePlayerListener?.let { player?.removeListener(it) }
        servicePlayerListener = null
        artworkExecutor.shutdownNow()
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        player?.release()
        player = null
        super.onDestroy()
    }
}

object InMemoryCookieJar : CookieJar {
    private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val host = url.host
        val list = store.getOrPut(host) { mutableListOf() }
        synchronized(list) {
            for (c in cookies) {
                list.removeAll { it.name == c.name }
                list.add(c)
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val result = mutableListOf<Cookie>()
        val host = url.host
        if (host.contains("youtube.com") || host.contains("google.com")) {
            Cookie.parse("https://www.youtube.com".toHttpUrl(), "CONSENT=YES+cb.20210328-17-p0.en+FX+667; Domain=.youtube.com; Path=/")?.let { result.add(it) }
            Cookie.parse("https://www.youtube.com".toHttpUrl(), "SOCS=CAI; Domain=.youtube.com; Path=/")?.let { result.add(it) }
        }
        for ((domain, list) in store) {
            if (host == domain || host.endsWith(".$domain")) {
                synchronized(list) {
                    result.addAll(list)
                }
            }
        }
        return result
    }
}

object VpnResilientDns : Dns {
    private val cache = ConcurrentHashMap<String, Pair<Long, List<InetAddress>>>()
    private val dohClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val now = System.currentTimeMillis()
        cache[hostname]?.let { (exp, list) ->
            if (now < exp && list.isNotEmpty()) return list
        }

        // 1. System DNS with IPv4 prioritized first (fixes VPNs with broken IPv6 tunnels)
        try {
            val sys = Dns.SYSTEM.lookup(hostname)
            if (sys.isNotEmpty()) {
                val sorted = sys.sortedBy { if (it is Inet4Address) 0 else 1 }
                cache[hostname] = (now + 10 * 60 * 1000L) to sorted
                return sorted
            }
        } catch (_: Exception) {}

        // 2. Fallback to DNS-over-HTTPS (Cloudflare 1.1.1.1 & Google 8.8.8.8) when VPN DNS blocks/drops queries
        val dohEndpoints = listOf(
            "https://1.1.1.1/dns-query?name=$hostname&type=A",
            "https://8.8.8.8/dns-query?name=$hostname&type=A"
        )
        for (endpoint in dohEndpoints) {
            try {
                val req = okhttp3.Request.Builder()
                    .url(endpoint)
                    .header("Accept", "application/dns-json")
                    .build()
                dohClient.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val bodyStr = res.body?.string() ?: ""
                        val answers = JSONObject(bodyStr).optJSONArray("Answer")
                        val ips = mutableListOf<InetAddress>()
                        if (answers != null) {
                            for (i in 0 until answers.length()) {
                                val item = answers.optJSONObject(i) ?: continue
                                if (item.optInt("type") == 1) {
                                    val ipStr = item.optString("data").trim()
                                    if (ipStr.isNotEmpty()) {
                                        ips.add(InetAddress.getByName(ipStr))
                                    }
                                }
                            }
                        }
                        if (ips.isNotEmpty()) {
                            cache[hostname] = (now + 10 * 60 * 1000L) to ips
                            return ips
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        throw UnknownHostException("Unable to resolve host $hostname")
    }
}

class OkHttpDownloader private constructor() : Downloader() {

    private val client: OkHttpClient
        get() = YouTubeBackend.sharedOkHttpClient

    override fun execute(request: Request): Response {
        val rawData = request.dataToSend()
        val body: RequestBody? = when {
            rawData != null -> rawData.toRequestBody(null)
            request.httpMethod().equals("POST", ignoreCase = true) -> ByteArray(0).toRequestBody(null)
            else -> null
        }

        val builder = okhttp3.Request.Builder()
            .method(request.httpMethod(), body)
            .url(request.url())

        for ((name, values) in request.headers()) {
            builder.removeHeader(name)
            for (value in values) {
                builder.addHeader(name, value)
            }
        }

        if (request.headers()["User-Agent"].isNullOrEmpty()) {
            builder.header("User-Agent", YouTubeBackend.USER_AGENT)
        }

        val okResponse = client.newCall(builder.build()).execute()
        if (okResponse.code == 429) {
            okResponse.close()
            throw ReCaptchaException("reCaptcha Challenge requested", request.url())
        }

        val responseBody = okResponse.body?.string()
        val latestUrl = okResponse.request.url.toString()

        return Response(
            okResponse.code,
            okResponse.message,
            okResponse.headers.toMultimap(),
            responseBody,
            latestUrl
        )
    }

    companion object {
        @Volatile
        private var instance: OkHttpDownloader? = null

        fun getInstance(): OkHttpDownloader {
            return instance ?: synchronized(this) {
                instance ?: OkHttpDownloader().also { instance = it }
            }
        }
    }
}
