package com.wangkm.player.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import com.wangkm.xplayer.model.PlayerUiLogic
import java.io.File
import java.io.FileOutputStream

/**
 * 播放截图：TextureView 直接取 bitmap；SurfaceView 用 PixelCopy 抓帧。
 * 保存到相册 Pictures/Xplayer（API29+ 走 MediaStore，低版本写外部存储目录）。
 */
object ScreenshotHelper {

    /** 在视图树里找第一个 TextureView / SurfaceView。 */
    fun findRenderView(root: View): View? {
        if (root is TextureView || root is SurfaceView) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findRenderView(root.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    /** 抓帧并保存；onResult(success, message)。 */
    fun capture(context: Context, playerRoot: View, positionMs: Long,
                onResult: (Boolean, String) -> Unit) {
        val render = findRenderView(playerRoot)
        if (render == null) { onResult(false, "未找到渲染视图"); return }
        when (render) {
            is TextureView -> {
                val bmp = try { render.bitmap } catch (e: Exception) { null }
                if (bmp == null) onResult(false, "抓帧失败")
                else save(context, bmp, positionMs, onResult)
            }
            is SurfaceView -> {
                if (render.width <= 0 || render.height <= 0) { onResult(false, "视图未就绪"); return }
                val bmp = Bitmap.createBitmap(render.width, render.height, Bitmap.Config.ARGB_8888)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    PixelCopy.request(render, bmp, { result ->
                        if (result == PixelCopy.SUCCESS) save(context, bmp, positionMs, onResult)
                        else onResult(false, "PixelCopy 抓帧失败($result)")
                    }, android.os.Handler(android.os.Looper.getMainLooper()))
                } else onResult(false, "系统版本不支持 SurfaceView 截图")
            }
            else -> onResult(false, "不支持的渲染视图")
        }
    }

    private fun save(context: Context, bmp: Bitmap, positionMs: Long,
                     onResult: (Boolean, String) -> Unit) {
        val name = PlayerUiLogic.screenshotFileName(System.currentTimeMillis(), positionMs)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Xplayer")
                }
                val uri = context.contentResolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("MediaStore insert 失败")
                context.contentResolver.openOutputStream(uri)?.use {
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                } ?: throw IllegalStateException("打开输出流失败")
                onResult(true, "截图已保存到相册 Pictures/Xplayer/$name")
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_PICTURES), "Xplayer").apply { mkdirs() }
                val file = File(dir, name)
                FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                onResult(true, "截图已保存 ${file.absolutePath}")
            }
        } catch (e: Exception) {
            onResult(false, "保存截图失败：${e.message}")
        }
    }
}
