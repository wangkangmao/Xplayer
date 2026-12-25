package com.wangkm.player.ui.compose

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.wangkm.player.ui.PlayerPrefs
import com.wangkm.xplayer.model.*

/**
 * 文件浏览器 + 历史页：MediaStore 扫描本地视频，排序/搜索接 MediaLibrary 逻辑；
 * 网络流 URL 打开接 StreamUrl 校验；历史列表点击续播。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    modifier: Modifier = Modifier,
    onPlay: (uri: String, title: String) -> Unit,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember { PlayerPrefs(context) }
    var tab by remember { mutableIntStateOf(0) } // 0 文件 1 历史
    var query by remember { mutableStateOf("") }
    var sortOrder by remember { mutableStateOf(MediaLibrary.SortOrder.DATE_DESC) }
    var showSort by remember { mutableStateOf(false) }
    var showUrl by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var historyVersion by remember { mutableIntStateOf(0) }

    val permission = if (Build.VERSION.SDK_INT >= 33)
        Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { granted = it }

    LaunchedEffect(granted) {
        if (granted) items = queryLocalVideos(context)
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("媒体库") },
            navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
            actions = {
                TextButton(onClick = { showUrl = true }) { Text("打开URL") }
                TextButton(onClick = { showSort = true }) { Text("排序") }
            }
        )
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("本地视频") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("播放历史") })
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            label = { Text("搜索") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        )

        if (tab == 0) {
            if (!granted) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("需要视频读取权限才能扫描本地视频")
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { launcher.launch(permission) }) { Text("授予权限") }
                }
            } else {
                val shown = MediaLibrary.sort(MediaLibrary.search(items, query), sortOrder)
                if (shown.isEmpty()) Text("没有找到视频", modifier = Modifier.padding(16.dp))
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(shown) { item ->
                        ListItem(
                            headlineContent = { Text(item.name) },
                            supportingContent = {
                                Text("${MediaLibrary.formatDuration(item.durationMs)} · " +
                                    "${MediaLibrary.formatSize(item.sizeBytes)} · ${item.folder}")
                            },
                            modifier = Modifier.clickable { onPlay(item.uri, item.name) }
                        )
                        HorizontalDivider()
                    }
                }
            }
        } else {
            val history = prefs.loadHistory().list()
                .filter { query.isBlank() || it.title.contains(query, ignoreCase = true) }
                .also { historyVersion }
            if (history.isEmpty()) Text("暂无播放历史", modifier = Modifier.padding(16.dp))
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(history) { entry ->
                    ListItem(
                        headlineContent = { Text(entry.title) },
                        supportingContent = {
                            Column {
                                Text(PlayerUiLogic.historySubtitle(entry))
                                if (entry.durationMs > 0)
                                    LinearProgressIndicator(
                                        progress = { entry.progress },
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                    )
                            }
                        },
                        trailingContent = {
                            TextButton(onClick = {
                                val h = prefs.loadHistory(); h.remove(entry.uri)
                                prefs.saveHistory(h); historyVersion++
                            }) { Text("删除") }
                        },
                        modifier = Modifier.clickable { onPlay(entry.uri, entry.title) }
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    if (showSort) {
        AlertDialog(
            onDismissRequest = { showSort = false },
            title = { Text("排序方式") },
            text = {
                Column {
                    listOf(
                        MediaLibrary.SortOrder.DATE_DESC to "日期（新到旧）",
                        MediaLibrary.SortOrder.DATE_ASC to "日期（旧到新）",
                        MediaLibrary.SortOrder.NAME_ASC to "名称 A-Z",
                        MediaLibrary.SortOrder.NAME_DESC to "名称 Z-A",
                        MediaLibrary.SortOrder.SIZE_DESC to "大小（大到小）",
                        MediaLibrary.SortOrder.DURATION_DESC to "时长（长到短）"
                    ).forEach { (order, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = sortOrder == order,
                                onClick = { sortOrder = order; showSort = false })
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSort = false }) { Text("关闭") } }
        )
    }

    if (showUrl) {
        var url by remember { mutableStateOf("") }
        val parsed = StreamUrl.parse(url)
        AlertDialog(
            onDismissRequest = { showUrl = false },
            title = { Text("打开网络流") },
            text = {
                Column {
                    OutlinedTextField(
                        value = url, onValueChange = { url = it },
                        label = { Text("URL（http/https/rtsp/rtmp…）") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    if (url.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (parsed.isValid)
                                "协议 ${parsed.protocol} · 类型 ${parsed.type}" +
                                    (parsed.host?.let { " · $it" } ?: "")
                            else parsed.error ?: "地址无效",
                            color = if (parsed.isValid) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = parsed.isValid,
                    onClick = {
                        showUrl = false
                        onPlay(url.trim(), parsed.host ?: url.trim())
                    }
                ) { Text("播放") }
            },
            dismissButton = { TextButton(onClick = { showUrl = false }) { Text("取消") } }
        )
    }
}

private fun queryLocalVideos(context: android.content.Context): List<MediaItem> {
    val result = mutableListOf<MediaItem>()
    val projection = arrayOf(
        MediaStore.Video.Media._ID,
        MediaStore.Video.Media.DISPLAY_NAME,
        MediaStore.Video.Media.SIZE,
        MediaStore.Video.Media.DURATION,
        MediaStore.Video.Media.DATE_MODIFIED,
        MediaStore.Video.Media.BUCKET_DISPLAY_NAME
    )
    try {
        context.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI, projection,
            null, null, MediaStore.Video.Media.DATE_MODIFIED + " DESC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val durIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
            val bucketIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val uri = android.content.ContentUris.withAppendedId(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id).toString()
                result.add(MediaItem(
                    uri = uri,
                    name = cursor.getString(nameIdx) ?: "未知视频",
                    sizeBytes = cursor.getLong(sizeIdx),
                    durationMs = cursor.getLong(durIdx),
                    modifiedAtMs = cursor.getLong(dateIdx) * 1000,
                    folder = cursor.getString(bucketIdx) ?: ""
                ))
            }
        }
    } catch (e: Exception) {
        Toast.makeText(context, "扫描本地视频失败：${e.message}", Toast.LENGTH_LONG).show()
    }
    return result
}
