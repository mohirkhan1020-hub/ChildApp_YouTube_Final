package com.example.childapp.youtube

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

val BgDark = Color(0xFF0B0B0F)
val SurfaceDark = Color(0xFF14141C)
val CardDark = Color(0xFF1C1C26)
val ChipBorder = Color(0xFF2E2E3E)
val AccentRed = Color(0xFFFF2E4C)
val AccentGreen = Color(0xFF4ADE80)
val AccentBlue = Color(0xFF60A5FA)
val AccentAmber = Color(0xFFFBBF24)
val TextSecondary = Color(0xFFA1A1B5)

@Composable
fun ShimmerVideoList() {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )
    val brush = Brush.linearGradient(
        colors = listOf(CardDark, Color(0xFF292938), CardDark),
        start = Offset(translateAnim - 300f, 0f),
        end = Offset(translateAnim, 200f)
    )

    LazyColumn(
        contentPadding = PaddingValues(vertical = 8.dp, horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(5) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(brush)
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .height(14.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(brush)
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .height(11.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(brush)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LoadMoreFooter() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            color = AccentRed,
            strokeWidth = 2.5.dp,
            modifier = Modifier.size(26.dp)
        )
    }
}

@Composable
fun ProVideoCard(video: VideoItemUi, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(CardDark)
        ) {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            val isLive = video.durationSec <= 0L
            Surface(
                color = if (isLive) AccentRed else Color(0xCC000000),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = 8.dp, vertical = if (video.watchedProgress > 0.02f) 11.dp else 8.dp)
            ) {
                Text(
                    text = YouTubeBackend.formatDuration(video.durationSec),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            if (video.watchedProgress > 0.02f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color(0x66FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(video.watchedProgress)
                            .background(AccentRed)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.Top) {
            if (!video.avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = video.avatarUrl,
                    contentDescription = video.channelName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(CardDark)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(CardDark),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        video.channelName.take(1).uppercase(),
                        color = AccentRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                val formattedDate = YouTubeBackend.formatUploadDate(video.uploadDate)
                val meta = buildList {
                    if (video.channelName.isNotBlank()) add(video.channelName)
                    if (video.viewCount > 0) add("${YouTubeBackend.formatCount(video.viewCount)} views")
                    if (!formattedDate.isNullOrBlank()) add(formattedDate)
                }.joinToString("  •  ")
                Text(
                    meta,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ProMiniPlayerBar(
    title: String,
    channel: String,
    thumbnailUrl: String?,
    isPlaying: Boolean,
    isAudioOnly: Boolean,
    progressFraction: Float,
    hasNext: Boolean,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CardDark,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ChipBorder),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .clickable { onExpand() }
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 56.dp, height = 36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceDark),
                    contentAlignment = Alignment.Center
                ) {
                    if (!thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = thumbnailUrl,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = AccentRed)
                    }
                    if (isAudioOnly) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0x99000000)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        title,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (isAudioOnly) "$channel • Audio Mode" else channel,
                        color = if (isAudioOnly) AccentGreen else TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onTogglePlay, modifier = Modifier.size(38.dp)) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.White
                    )
                }

                if (hasNext) {
                    IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White)
                    }
                }

                IconButton(onClick = onClose, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(Color(0x33FFFFFF))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                        .background(if (isAudioOnly) AccentGreen else AccentRed)
                )
            }
        }
    }
}

@Composable
fun GestureOverlayPill(
    text: String,
    progress: Float?,
    type: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xD914141E),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, Color(0x44FFFFFF)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (type) {
                    "brightness" -> {
                        Icon(Icons.Rounded.Brightness6, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(7.dp))
                    }
                    "volume" -> {
                        Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(7.dp))
                    }
                }
                Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            if (progress != null) {
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .width(110.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0x44FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .background(if (type == "brightness") AccentAmber else AccentBlue)
                    )
                }
            }
        }
    }
}

@Composable
fun InfoBadgePill(icon: ImageVector, label: String, tint: Color) {
    Surface(color = CardDark, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, ChipBorder)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, color = tint, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun ActionChip(icon: ImageVector, label: String, isHighlighted: Boolean = false, onClick: () -> Unit) {
    Surface(
        color = if (isHighlighted) Color(0xFF2B161E) else CardDark,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, if (isHighlighted) AccentRed else ChipBorder),
        modifier = Modifier.clickable { onClick() }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Icon(icon, contentDescription = label, tint = if (isHighlighted) AccentRed else Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun QualityPickerDialog(
    qualities: List<VideoQualityOption>,
    currentQualityLabel: String,
    isAudioOnlyMode: Boolean,
    hasAudioOnly: Boolean,
    onSelectQuality: (VideoQualityOption) -> Unit,
    onSelectAudioOnly: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("Stream Quality", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn {
                if (hasAudioOnly) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectAudioOnly() }
                                .padding(vertical = 12.dp, horizontal = 8.dp)
                        ) {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Audio Only (Data Saver)",
                                color = if (isAudioOnlyMode) AccentGreen else Color.White,
                                fontWeight = if (isAudioOnlyMode) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (isAudioOnlyMode) Icon(Icons.Rounded.Check, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                items(qualities) { opt ->
                    val selected = !isAudioOnlyMode && opt.label == currentQualityLabel
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectQuality(opt) }
                            .padding(vertical = 12.dp, horizontal = 8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.HighQuality,
                            contentDescription = null,
                            tint = if (selected) AccentRed else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            opt.label,
                            color = if (selected) AccentRed else Color.White,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = AccentRed, modifier = Modifier.size(18.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = AccentRed) } }
    )
}

@Composable
fun SpeedPickerDialog(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val speeds = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("Playback Speed", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn {
                items(speeds) { sp ->
                    val selected = sp == currentSpeed
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectSpeed(sp) }
                            .padding(vertical = 11.dp, horizontal = 8.dp)
                    ) {
                        Text(
                            text = if (sp == 1.0f) "1.0x (Normal)" else "${sp}x",
                            color = if (selected) AccentRed else Color.White,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = AccentRed, modifier = Modifier.size(18.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = AccentRed) } }
    )
}

@Composable
fun SubtitlePickerDialog(
    subtitles: List<SubtitleOption>,
    currentSubtitleLabel: String,
    onDisable: () -> Unit,
    onSelect: (SubtitleOption) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("Subtitles (CC)", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onDisable() }
                            .padding(vertical = 11.dp, horizontal = 8.dp)
                    ) {
                        Text(
                            "Off",
                            color = if (currentSubtitleLabel == "Off") AccentRed else Color.White,
                            fontWeight = if (currentSubtitleLabel == "Off") FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        if (currentSubtitleLabel == "Off") Icon(Icons.Rounded.Check, contentDescription = null, tint = AccentRed, modifier = Modifier.size(18.dp))
                    }
                }
                items(subtitles) { sub ->
                    val selected = sub.label == currentSubtitleLabel
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(sub) }
                            .padding(vertical = 11.dp, horizontal = 8.dp)
                    ) {
                        Text(
                            sub.label,
                            color = if (selected) AccentRed else Color.White,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = AccentRed, modifier = Modifier.size(18.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = AccentRed) } }
    )
}

@Composable
fun SleepTimerDialog(
    remainingMinutes: Int?,
    onSetMinutes: (Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(null to "Off", 15 to "15 Minutes", 30 to "30 Minutes", 45 to "45 Minutes", 60 to "60 Minutes")
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("Sleep Timer", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                options.forEach { (mins, label) ->
                    val selected = (mins == null && remainingMinutes == null) ||
                        (mins != null && remainingMinutes != null && remainingMinutes > 0 && mins == remainingMinutes)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSetMinutes(mins) }
                            .padding(vertical = 11.dp, horizontal = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = if (selected) AccentAmber else TextSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            label,
                            color = if (selected) AccentAmber else Color.White,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = AccentRed) } }
    )
}

@Composable
fun DownloadPickerDialog(
    bestHdVideoUrl: String?,
    bestHdLabel: String,
    bestMuxedUrl: String?,
    bestAudioM4aUrl: String?,
    onDownloadHd: () -> Unit,
    onDownloadMuxed: () -> Unit,
    onDownloadAudio: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("Download Offline", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (bestHdVideoUrl != null && bestAudioM4aUrl != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onDownloadHd() }
                            .padding(vertical = 12.dp, horizontal = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("HD Video ($bestHdLabel MP4)", color = AccentGreen, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Chunked Anti-Drop • MediaMuxer", color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
                if (bestMuxedUrl != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onDownloadMuxed() }
                            .padding(vertical = 12.dp, horizontal = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Standard Video (Muxed MP4)", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Fast Download • System Manager", color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
                if (bestAudioM4aUrl != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onDownloadAudio() }
                            .padding(vertical = 12.dp, horizontal = 8.dp)
                    ) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Audio Only (M4A)", color = AccentBlue, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Music & Podcasts • Small Size", color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
                if (bestHdVideoUrl == null && bestMuxedUrl == null && bestAudioM4aUrl == null) {
                    Text("No downloadable streams available for this video.", color = TextSecondary, fontSize = 13.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = AccentRed) } }
    )
}
