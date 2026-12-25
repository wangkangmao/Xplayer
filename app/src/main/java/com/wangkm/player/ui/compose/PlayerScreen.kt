package com.wangkm.player.ui.compose

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.wangkm.player.ui.PlayerPrefs
import com.wangkm.player.ui.ScreenshotHelper
import com.wangkm.xplayer.model.*
import com.wangkm.xplayer.widget.VideoPlayer
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 播放页 UI 接线：手势（进度/亮度/音量/双击/长按加速）、倍速菜单、睡眠定时、
 * A-B 循环、书签、字幕样式设置、截图，全部接到 xplayer/model 逻辑层与持久化。
 */
@Composable
fun PlayerScreen(
    videoPath: String,
    title: String = videoPath.substringAfterLast('/'),
    modifier: Modifier = Modifier,
    onPlayerCreated: (VideoPlayer) -> Unit = {},
    onExit: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember { PlayerPrefs(context) }
    var player by remember { mutableStateOf<VideoPlayer?>(null) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(prefs.loadSpeed()) }
    var gestureText by remember { mutableStateOf("") }
    var subtitleSettings by remember { mutableStateOf(prefs.loadSubtitleSettings()) }
    var subtitleTrack by remember { mutableStateOf<SubtitleTrack?>(null) }

    // 自动匹配同目录同名外挂字幕（.srt/.vtt），本地文件才尝试
    LaunchedEffect(videoPath) {
        subtitleTrack = withContext(Dispatchers.IO) {
            SubtitleParser.siblingCandidates(videoPath)
                .map { File(it) }
                .firstOrNull { it.isFile }
                ?.let { runCatching { SubtitleTrack(SubtitleParser.parse(it.readText())) }.getOrNull() }
                ?.takeIf { !it.isEmpty }
        }
    }
    var bookmarksVersion by remember { mutableIntStateOf(0) }
    val bookmarks = remember { prefs.loadBookmarks() }

    var showSpeed by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var showSubtitle by remember { mutableStateOf(false) }
    var sleepLabel by remember { mutableStateOf("") }
    var abLabel by remember { mutableStateOf("") }

    val features = remember {
        PlaybackFeatures(
            onPauseRequested = { player?.pause() },
            onSeekRequested = { player?.seekTo(it) }
        ).also { it.history.let { h ->
            // 把持久化历史灌入协调器
            val loaded = prefs.loadHistory()
            loaded.list().reversed().forEach { e ->
                h.record(e.uri, e.title, e.positionMs, e.durationMs, e.lastPlayedAtMs)
            }
        } }
    }
    abLabel = PlayerUiLogic.abButtonLabel(features.abRepeat)

    // 进度轮询：驱动 A-B/睡眠/历史，并刷新 UI
    LaunchedEffect(videoPath) {
        val resumePos = features.onPlayStarted(videoPath, title)
        var resumed = resumePos <= 0
        while (true) {
            delay(500)
            val p = player ?: continue
            positionMs = p.getCurrentPosition()
            durationMs = p.getDuration()
            playing = p.isPlaying()
            if (!resumed && durationMs > 0) { p.seekTo(resumePos); resumed = true }
            features.onProgress(positionMs, durationMs, System.currentTimeMillis())
            sleepLabel = PlayerUiLogic.sleepTimerLabel(features.sleepTimer, System.currentTimeMillis())
            prefs.saveHistory(features.history)
        }
    }
    DisposableEffect(videoPath) {
        onDispose {
            features.onPlaybackStopped(System.currentTimeMillis())
            prefs.saveHistory(features.history)
        }
    }

    Box(modifier = modifier.background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                VideoPlayer(ctx).apply {
                    initController()
                    setDataSource(videoPath)
                    setSpeed(speed)
                    player = this
                    onPlayerCreated(this)
                    prepareAsync()
                }
            },
            update = { it.setSpeed(speed) },
            modifier = Modifier.fillMaxSize()
        )

        // 手势层
        Box(
            modifier = Modifier.fillMaxSize()
                .pointerInput(videoPath) {
                    var zone = GestureMapper.Zone.NONE
                    var startX = 0f; var startY = 0f
                    var startValue = 0f; var startPos = 0L; var seekTarget = 0L
                    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    detectDragGestures(
                        onDragStart = { offset ->
                            startX = offset.x; startY = offset.y
                            zone = GestureMapper.Zone.NONE
                            startPos = player?.getCurrentPosition() ?: 0L
                            startValue = 0f
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val dx = change.position.x - startX
                            val dy = change.position.y - startY
                            if (zone == GestureMapper.Zone.NONE) {
                                zone = GestureMapper.classify(startX, size.width.toFloat(), dx, dy)
                                startValue = when (zone) {
                                    GestureMapper.Zone.BRIGHTNESS -> currentBrightness(context)
                                    GestureMapper.Zone.VOLUME -> {
                                        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                        if (max > 0) audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max else 0f
                                    }
                                    else -> 0f
                                }
                            }
                            when (zone) {
                                GestureMapper.Zone.BRIGHTNESS -> {
                                    val v = GestureMapper.verticalValue(startValue, dy, size.height.toFloat())
                                    setBrightness(context, v)
                                    gestureText = PlayerUiLogic.gestureLabel(zone, v, 0)
                                }
                                GestureMapper.Zone.VOLUME -> {
                                    val v = GestureMapper.verticalValue(startValue, dy, size.height.toFloat())
                                    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v * max).toInt(), 0)
                                    gestureText = PlayerUiLogic.gestureLabel(zone, v, 0)
                                }
                                GestureMapper.Zone.SEEK -> {
                                    val target = GestureMapper.seekPosition(
                                        startPos, dx, size.width.toFloat(), durationMs)
                                    seekTarget = target
                                    gestureText = PlayerUiLogic.gestureLabel(zone, 0f, target - startPos) +
                                        "  " + MediaLibrary.formatDuration(target)
                                }
                                GestureMapper.Zone.NONE -> {}
                            }
                        },
                        onDragEnd = {
                            if (zone == GestureMapper.Zone.SEEK) player?.seekTo(seekTarget)
                            gestureText = ""
                            zone = GestureMapper.Zone.NONE
                        }
                    )
                }
                .pointerInput(videoPath) {
                    detectTapGestures(
                        onDoubleTap = { offset ->
                            when (GestureMapper.doubleTapAction(offset.x, size.width.toFloat())) {
                                GestureMapper.DoubleTapAction.REWIND ->
                                    player?.seekTo((positionMs - GestureMapper.DOUBLE_TAP_SEEK_MS).coerceAtLeast(0))
                                GestureMapper.DoubleTapAction.FORWARD ->
                                    player?.seekTo(positionMs + GestureMapper.DOUBLE_TAP_SEEK_MS)
                                GestureMapper.DoubleTapAction.TOGGLE_PLAY -> player?.togglePlay()
                            }
                        },
                        onLongPress = {
                            val boosted = PlaybackSpeed.boosted(speed)
                            player?.setSpeed(boosted)
                            gestureText = "长按加速 ${PlaybackSpeed.format(boosted)}"
                        },
                        onPress = {
                            tryAwaitRelease()
                            player?.setSpeed(speed)
                            if (gestureText.startsWith("长按")) gestureText = ""
                        }
                    )
                }
        )

        // 外挂字幕覆盖层：样式/延迟来自字幕设置
        val currentCue = subtitleTrack?.cueAt(positionMs, subtitleSettings.delayMs)
        if (currentCue != null) {
            Text(
                currentCue.text,
                color = Color(subtitleSettings.textColor),
                style = TextStyle(
                    fontSize = (18 * subtitleSettings.textScale).sp,
                    shadow = if (subtitleSettings.edgeEnabled)
                        Shadow(Color.Black, Offset(2f, 2f), 4f) else null
                ),
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = (72 + subtitleSettings.bottomMarginFraction * 200).dp)
                    .background(Color(subtitleSettings.backgroundColor))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }

        if (gestureText.isNotEmpty()) {
            Text(
                gestureText, color = Color.White,
                modifier = Modifier.align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.6f)).padding(12.dp)
            )
        }

        // 底部控制栏
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f)).padding(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(MediaLibrary.formatDuration(positionMs), color = Color.White)
                Slider(
                    value = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f,
                    onValueChange = { if (durationMs > 0) player?.seekTo((it * durationMs).toLong()) },
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                Text(MediaLibrary.formatDuration(durationMs), color = Color.White)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { player?.togglePlay() }) {
                    Text(if (playing) "暂停" else "播放", color = Color.White)
                }
                TextButton(onClick = { showSpeed = true }) {
                    Text(PlaybackSpeed.format(speed), color = Color.White)
                }
                TextButton(onClick = { showSleep = true }) { Text("睡眠", color = Color.White) }
                TextButton(onClick = {
                    when (PlayerUiLogic.abButtonState(features.abRepeat)) {
                        PlayerUiLogic.AbButtonState.SET_A -> features.abRepeat.setA(positionMs)
                        PlayerUiLogic.AbButtonState.SET_B ->
                            if (!features.abRepeat.setB(positionMs))
                                Toast.makeText(context, "B 点需在 A 点后至少 0.5 秒", Toast.LENGTH_SHORT).show()
                        PlayerUiLogic.AbButtonState.CLEAR -> features.abRepeat.clear()
                    }
                    abLabel = PlayerUiLogic.abButtonLabel(features.abRepeat)
                }) { Text("A-B", color = Color.White) }
                TextButton(onClick = { showBookmarks = true }) { Text("书签", color = Color.White) }
                TextButton(onClick = { showSubtitle = true }) { Text("字幕", color = Color.White) }
                TextButton(onClick = {
                    val p = player
                    if (p != null) ScreenshotHelper.capture(context, p, positionMs) { ok, msg ->
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                }) { Text("截图", color = Color.White) }
                TextButton(onClick = onExit) { Text("退出", color = Color.White) }
            }
            if (sleepLabel.isNotEmpty() && features.sleepTimer.isActive)
                Text(sleepLabel, color = Color.LightGray)
            if (features.abRepeat.hasA) Text(abLabel, color = Color.LightGray)
        }
    }

    if (showSpeed) {
        AlertDialog(
            onDismissRequest = { showSpeed = false },
            title = { Text("播放速度") },
            text = {
                LazyColumn {
                    items(PlaybackSpeed.STEPS) { step ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(PlaybackSpeed.format(step))
                            if (PlayerUiLogic.isSpeedSelected(speed, step)) Text("✓")
                            TextButton(onClick = {
                                speed = step; prefs.saveSpeed(step); showSpeed = false
                            }) { Text("选择") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSpeed = false }) { Text("关闭") } }
        )
    }

    if (showSleep) {
        AlertDialog(
            onDismissRequest = { showSleep = false },
            title = { Text("睡眠定时") },
            text = {
                Column {
                    SleepTimer.PRESETS.forEach { minutes ->
                        TextButton(onClick = {
                            features.sleepTimer.start(System.currentTimeMillis(), minutes)
                            showSleep = false
                        }) { Text(SleepTimer.presetLabel(minutes)) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSleep = false }) { Text("关闭") } }
        )
    }

    if (showBookmarks) {
        AlertDialog(
            onDismissRequest = { showBookmarks = false },
            title = { Text("书签") },
            text = {
                Column {
                    TextButton(onClick = {
                        bookmarks.add(videoPath, positionMs, "", System.currentTimeMillis())
                        prefs.saveBookmarks(bookmarks); bookmarksVersion++
                    }) { Text("＋ 在当前位置添加书签 ${MediaLibrary.formatDuration(positionMs)}") }
                    val list = bookmarks.list(videoPath).also { bookmarksVersion }
                    if (list.isEmpty()) Text("暂无书签")
                    LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                        items(list) { b ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = { player?.seekTo(b.positionMs); showBookmarks = false }) {
                                    Text(MediaLibrary.formatDuration(b.positionMs) +
                                        if (b.label.isNotBlank()) " ${b.label}" else "")
                                }
                                TextButton(onClick = {
                                    bookmarks.remove(videoPath, b.positionMs)
                                    prefs.saveBookmarks(bookmarks); bookmarksVersion++
                                }) { Text("删除") }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBookmarks = false }) { Text("关闭") } }
        )
    }

    if (showSubtitle) {
        SubtitleStyleDialog(
            settings = subtitleSettings,
            onChange = { subtitleSettings = it; prefs.saveSubtitleSettings(it) },
            onDismiss = { showSubtitle = false }
        )
    }
}

@Composable
private fun SubtitleStyleDialog(
    settings: SubtitleSettings,
    onChange: (SubtitleSettings) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("字幕样式") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("字号 ${(settings.textScale * 100).toInt()}%")
                Slider(
                    value = settings.textScale,
                    onValueChange = { onChange(settings.copy(textScale = it).normalized()) },
                    valueRange = 0.5f..2.0f
                )
                Text("文字颜色")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubtitleSettings.COLOR_PRESETS.forEach { color ->
                        Button(
                            onClick = { onChange(settings.copy(textColor = color)) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(color))
                        ) { Text(if (settings.textColor == color) "✓" else "字", color = Color.Black) }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("文字描边")
                    Switch(checked = settings.edgeEnabled,
                        onCheckedChange = { onChange(settings.copy(edgeEnabled = it)) })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("字幕延迟 ${settings.delayLabel()}")
                    Row {
                        TextButton(onClick = { onChange(settings.adjustDelay(-500)) }) { Text("-0.5s") }
                        TextButton(onClick = { onChange(settings.adjustDelay(500)) }) { Text("+0.5s") }
                    }
                }
                // 预览
                Box(
                    modifier = Modifier.fillMaxWidth().background(Color.DarkGray).padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "字幕预览 Subtitle",
                        color = Color(settings.textColor),
                        fontSize = (16 * settings.textScale).let {
                            androidx.compose.ui.unit.TextUnit(it, androidx.compose.ui.unit.TextUnitType.Sp)
                        }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } }
    )
}

private fun currentBrightness(context: Context): Float {
    val activity = context as? Activity ?: return 0.5f
    val b = activity.window.attributes.screenBrightness
    return if (b < 0) 0.5f else b.coerceIn(0f, 1f)
}

private fun setBrightness(context: Context, value: Float) {
    val activity = context as? Activity ?: return
    val attrs = activity.window.attributes
    attrs.screenBrightness = value.coerceIn(0.01f, 1f)
    activity.window.attributes = attrs
}
