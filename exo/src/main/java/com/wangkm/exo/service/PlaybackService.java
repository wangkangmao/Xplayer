package com.wangkm.exo.service;

import android.content.Intent;

import androidx.annotation.Nullable;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;

/**
 * 后台/息屏播放服务（Media3 MediaSessionService）。
 * 对标 VLC / MX Player 的后台播放与通知栏控制。
 *
 * 使用方式：Activity 通过 MediaController 连接本服务拿到 Player，
 * 或直接 startService 后由本服务持有 ExoPlayer 实例持续播放；
 * 任务被划掉时（onTaskRemoved）若未在播放则自动停止，避免常驻。
 *
 * 注意：需要在 app Manifest 声明 FOREGROUND_SERVICE_MEDIA_PLAYBACK 权限
 * （已声明），Android 13+ 通知栏控制还需运行时 POST_NOTIFICATIONS 授权。
 */
@UnstableApi
public class PlaybackService extends MediaSessionService {

    private MediaSession mediaSession;

    @Override
    public void onCreate() {
        super.onCreate();
        ExoPlayer player = new ExoPlayer.Builder(this).build();
        mediaSession = new MediaSession.Builder(this, player).build();
    }

    @Nullable
    @Override
    public MediaSession onGetSession(MediaSession.ControllerInfo controllerInfo) {
        return mediaSession;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        if (mediaSession != null) {
            // 未在播放时随任务一起停掉；在播放则保持后台播放
            if (!mediaSession.getPlayer().isPlaying()) {
                stopSelf();
            }
        }
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        if (mediaSession != null) {
            mediaSession.getPlayer().release();
            mediaSession.release();
            mediaSession = null;
        }
        super.onDestroy();
    }
}
