package com.wangkm.exo.media.core;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.view.Surface;
import android.view.SurfaceHolder;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import com.wangkm.exo.media.ExoMediaSourceHelper;
import com.wangkm.xplayer.base.AbstractMediaPlayer;
import com.wangkm.xplayer.media.IMediaPlayer;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * created by wangkm
 * Desc:EXO解码器示例
 */
@UnstableApi
public class ExoMediaPlayer extends AbstractMediaPlayer implements Player.Listener {

    private ExoPlayer mMediaPlayer;
    private boolean isPlaying;//用这个boolean标记是否首帧播放

    public ExoMediaPlayer(Context context) {
        super(context);
        isPlaying=false;
        mMediaPlayer = new ExoPlayer.Builder(context,
                new DefaultRenderersFactory(context),
                new DefaultMediaSourceFactory(context))
                .build();
        mMediaPlayer.addListener(this);
    }

    public ExoPlayer getMediaPlayer() {
        return mMediaPlayer;
    }

    @Override
    public void setLooping(boolean loop) {
        if(null!=mMediaPlayer) mMediaPlayer.setRepeatMode(loop?Player.REPEAT_MODE_ALL:Player.REPEAT_MODE_OFF);
    }

    @Override
    public void setVolume(float leftVolume, float rightVolume) {
        if(null!=mMediaPlayer) mMediaPlayer.setVolume((leftVolume+rightVolume)/2);
    }

    @Override
    public void setBufferTimeMax(float timeSecond) {
        //不支持
    }

    @Override
    public void setSurface(Surface surface) {
        if(null!=mMediaPlayer) mMediaPlayer.setVideoSurface(surface);
    }

    @Override
    public void setDisplay(SurfaceHolder surfaceHolder) {
//        if(null!=mMediaPlayer) mMediaPlayer.setDisplay(surfaceHolder);
        if(null!=surfaceHolder){
            setSurface(surfaceHolder.getSurface());
        }else{
            setSurface(null);
        }
    }

    @Override
    public void setDataSource(String dataSource) throws IOException, IllegalArgumentException, SecurityException, IllegalStateException {
        setDataSource(dataSource,null);
    }

    @Override
    public void setDataSource(String dataSource, Map<String, String> headers) throws IOException, IllegalArgumentException, SecurityException, IllegalStateException {
        if(null!=mMediaPlayer) mMediaPlayer.setMediaSource(ExoMediaSourceHelper.getInstance(getContext()).getMediaSource(dataSource,headers));
    }

    @Override
    public void setDataSource(AssetFileDescriptor dataSource) throws IOException, IllegalArgumentException, IllegalStateException {
        //Exo不支持
    }

    @Override
    public void setTimeout(long prepareTimeout, long readTimeout) {
        //Exo不支持
    }

    @Override
    public void setSpeed(float speed) {
        if(null!=mMediaPlayer){
            PlaybackParameters parameters=new PlaybackParameters(speed);
            mMediaPlayer.setPlaybackParameters(parameters);
        }
    }

    @Override
    public void seekTo(long msec) throws IllegalStateException {
        seekTo(msec,true);
    }

    @Override
    public void seekTo(long msec, boolean accurate) throws IllegalStateException {
        if(null!=mMediaPlayer) mMediaPlayer.seekTo(msec);
    }

    /**
     * 是否正在播放 ExoMediaPlayer 解码器这个方法只能在main线程中被调用,否则会报错误：java.lang.IllegalStateException: Player is accessed on the wrong thread.
     * @return 返回是否正在播放
     */
    @Override
    public boolean isPlaying() {
        if (mMediaPlayer == null)
            return false;
        int state = mMediaPlayer.getPlaybackState();
        switch (state) {
            case Player.STATE_BUFFERING:
            case Player.STATE_READY:
                return mMediaPlayer.getPlayWhenReady();
            case Player.STATE_IDLE:
            case Player.STATE_ENDED:
            default:
                return false;
        }
    }

    /**
     * ExoMediaPlayer 解码器这个方法只能在main线程中被调用,否则会报错误：java.lang.IllegalStateException: Player is accessed on the wrong thread.
     * @return 返回当前正在播放的位置
     */
    @Override
    public long getCurrentPosition() {
        if(null!=mMediaPlayer){
            if(null!=mListener) mListener.onBufferUpdate(this,mMediaPlayer.getBufferedPercentage());
            return mMediaPlayer.getCurrentPosition();
        }
        return 0;
    }

    /**
     * ExoMediaPlayer 解码器这个方法只能在main线程中被调用,否则会报错误：java.lang.IllegalStateException: Player is accessed on the wrong thread.
     * @return
     */
    @Override
    public long getDuration() {
        if(null!=mMediaPlayer){
            return mMediaPlayer.getDuration();
        }
        return 0;
    }

    @Override
    public int getBuffer() {
        try {
            if(null!=mMediaPlayer){
                return mMediaPlayer.getBufferedPercentage();
            }
        }catch (Throwable e){
            e.printStackTrace();
        }
        return 0;
    }

    @Override
    public void prepare() throws IOException, IllegalStateException {
        isPlaying=false;
        if(null!=mMediaPlayer) mMediaPlayer.prepare();
    }

    @Override
    public void prepareAsync() throws IllegalStateException {
        isPlaying=false;
        if(null!=mMediaPlayer) mMediaPlayer.prepare();
    }

    @Override
    public void start() {
        if(null!=mMediaPlayer) mMediaPlayer.setPlayWhenReady(true);
    }

    @Override
    public void pause() {
        if(null!=mMediaPlayer) mMediaPlayer.setPlayWhenReady(false);
    }

    @Override
    public void stop() {
        if(null!=mMediaPlayer) mMediaPlayer.stop();
    }

    @Override
    public void reset() {
        if (mMediaPlayer != null) {
            mMediaPlayer.stop();
            mMediaPlayer.clearMediaItems();
            mMediaPlayer.setVideoSurface(null);
        }
    }

    @Override
    public void release() {
        if (mMediaPlayer != null) {
            mMediaPlayer.removeListener(this);
            mMediaPlayer.release();
        }
        super.release();
    }


    //==========================================轨道（音轨/字幕轨）==========================================

    /** 一条可选轨道的描述，供宿主 UI 展示与选择。 */
    public static final class TrackInfo {
        public final int groupIndex;
        public final int trackIndex;
        public final int trackType; // C.TRACK_TYPE_AUDIO / C.TRACK_TYPE_TEXT
        public final String language;
        public final String label;
        public final boolean selected;
        public final boolean supported;

        TrackInfo(int groupIndex, int trackIndex, int trackType, String language,
                  String label, boolean selected, boolean supported) {
            this.groupIndex = groupIndex;
            this.trackIndex = trackIndex;
            this.trackType = trackType;
            this.language = language;
            this.label = label;
            this.selected = selected;
            this.supported = supported;
        }
    }

    /** 列出指定类型的轨道，如 C.TRACK_TYPE_AUDIO（音轨）、C.TRACK_TYPE_TEXT（字幕轨）。 */
    public List<TrackInfo> getTracks(int trackType) {
        if (mMediaPlayer == null) return Collections.emptyList();
        List<TrackInfo> result = new ArrayList<>();
        List<Tracks.Group> groups = mMediaPlayer.getCurrentTracks().getGroups();
        for (int g = 0; g < groups.size(); g++) {
            Tracks.Group group = groups.get(g);
            if (group.getType() != trackType) continue;
            for (int i = 0; i < group.length; i++) {
                Format format = group.getTrackFormat(i);
                result.add(new TrackInfo(g, i, trackType, format.language, format.label,
                        group.isTrackSelected(i), group.isTrackSupported(i)));
            }
        }
        return result;
    }

    public List<TrackInfo> getAudioTracks() { return getTracks(C.TRACK_TYPE_AUDIO); }

    public List<TrackInfo> getSubtitleTracks() { return getTracks(C.TRACK_TYPE_TEXT); }

    /** 选择一条轨道（音轨或字幕轨）。 */
    public void selectTrack(TrackInfo track) {
        if (mMediaPlayer == null || track == null) return;
        List<Tracks.Group> groups = mMediaPlayer.getCurrentTracks().getGroups();
        if (track.groupIndex < 0 || track.groupIndex >= groups.size()) return;
        TrackSelectionParameters params = mMediaPlayer.getTrackSelectionParameters()
                .buildUpon()
                .setOverrideForType(new TrackSelectionOverride(
                        groups.get(track.groupIndex).getMediaTrackGroup(), track.trackIndex))
                .build();
        mMediaPlayer.setTrackSelectionParameters(params);
    }

    /** 关闭字幕轨。 */
    public void disableSubtitles() {
        if (mMediaPlayer == null) return;
        TrackSelectionParameters params = mMediaPlayer.getTrackSelectionParameters()
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build();
        mMediaPlayer.setTrackSelectionParameters(params);
    }

    //==========================================EXO解码器回调=========================================

    @Override
    public void onPlaybackStateChanged(int playbackState) {
//        Logger.d(TAG,"onPlaybackStateChanged-->playbackState:"+playbackState+",isPlaying:"+isPlaying);
        switch (playbackState) {
            case Player.STATE_BUFFERING:
                if(null!=mListener) mListener.onInfo(this, IMediaPlayer.MEDIA_INFO_BUFFERING_START,0);
                break;
            case Player.STATE_READY:
                if(null!=mMediaPlayer) mMediaPlayer.setPlayWhenReady(true);
                if(null!=mListener){
                    if(isPlaying){
                        mListener.onInfo(this, IMediaPlayer.MEDIA_INFO_BUFFERING_END,0);//如果还未进行过播放,则被认为是首帧播放
                    }else{
                        mListener.onPrepared(this);
                        mListener.onInfo(this, IMediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START,0);//如果还未进行过播放,则被认为是首帧播放
                    }
                }
                isPlaying=true;
                break;
            case Player.STATE_ENDED:
                if(null!=mListener) mListener.onCompletion(this);
                break;
            default:
                if(null!=mListener) mListener.onInfo(this, playbackState,0);
        }
    }

    @Override
    public void onPlayerError(PlaybackException error) {
        if(null!=mListener) mListener.onError(this,error.errorCode,0);
    }

    @Override
    public void onVideoSizeChanged(VideoSize videoSize) {
        if(null!=mListener) mListener.onVideoSizeChanged(this, videoSize.width, videoSize.height,0,0);
    }
}