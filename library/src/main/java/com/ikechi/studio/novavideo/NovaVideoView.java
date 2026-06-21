package com.ikechi.studio.novavideo;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.RectF;
import android.net.Uri;
import android.util.AttributeSet;
import android.view.TextureView;
import android.widget.FrameLayout;

import com.ikechi.studio.IkLog;
import com.ikechi.studio.novavideo.core.PlayerStateListener;
import com.ikechi.studio.novavideo.core.VideoPlayerEngine;
import com.ikechi.studio.novavideo.export.VideoExporter;
import com.ikechi.studio.novavideo.filters.BaseVideoFilter;
import com.ikechi.studio.novavideo.graph.ShaderGraph;

import java.io.IOException;
import java.util.List;

public class NovaVideoView extends FrameLayout {
    private static final String TAG = "NovaVideoView";
    private TextureView textureView;
    private VideoPlayerEngine engine;
    private boolean surfaceAvailable = false;

    public NovaVideoView(Context context) {
        super(context);
        init(context);
    }

    public NovaVideoView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public NovaVideoView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        try {
            IkLog.d(TAG, "NovaVideoView.init() started");
            textureView = new TextureView(context);
            addView(textureView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            IkLog.d(TAG, "TextureView created and added");

            engine = new VideoPlayerEngine();
            NovaEngine.getInstance().setEngine(engine);
            IkLog.d(TAG, "VideoPlayerEngine created");

            // Set default state listener for detailed logging
            engine.setPlayerStateListener(new PlayerStateListener() {
                @Override
                public void onRendererReady() {
                    IkLog.d(TAG, "STATE: Renderer ready");
                }

                @Override
                public void onDecoderReady() {
                    IkLog.d(TAG, "STATE: Decoder ready");
                }

                @Override
                public void onAudioReady() {
                    IkLog.d(TAG, "STATE: Audio ready");
                }

                @Override
                public void onEngineReady() {
                    IkLog.d(TAG, "STATE: Engine fully ready — all components initialized");
                }

                @Override
                public void onPlaybackStarted() {
                    IkLog.d(TAG, "STATE: Playback started");
                }

                @Override
                public void onFrameRendered(int frameCount) {
                    // Logged at intervals by the renderer itself
                }

                @Override
                public void onPlaybackPaused() {
                    IkLog.d(TAG, "STATE: Playback paused");
                }

                @Override
                public void onPlaybackComplete() {
                    IkLog.d(TAG, "STATE: Playback complete");
                }

                @Override
                public void onError(String component, String message) {
                    IkLog.e(TAG, "STATE ERROR: " + component + " - " + message);
                }

                @Override
                public void onEngineReleased() {
                    IkLog.d(TAG, "STATE: Engine released");
                }

                @Override
                public void onPerformanceMetrics(float fps, float javaHeapMB, float nativeHeapMB, int glTextureCount) {
                    // Logged by the engine itself
                }
            });

            textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
                @Override
                public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture surface, int width, int height) {
                    IkLog.d(TAG, "Surface available: " + width + "x" + height);
                    surfaceAvailable = true;
                    try {
                        engine.setSurfaceTexture(surface, width, height);
                    } catch (Exception e) {
                        IkLog.e(TAG, "Error setting surface texture", e);
                    }
                }

                @Override
                public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture surface, int width, int height) {
                    try {
                        engine.setSurfaceSize(width, height);
                    } catch (Exception e) {
                        IkLog.e(TAG, "Error on surface size change", e);
                    }
                }

                @Override
                public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture surface) {
                    surfaceAvailable = false;
                    try {
                        engine.releaseSurface();
                    } catch (Exception e) {
                        IkLog.e(TAG, "Error releasing surface", e);
                    }
                    return true;
                }

                @Override
                public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture surface) {}
            });
            IkLog.d(TAG, "SurfaceTextureListener set up");
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: NovaVideoView.init()", e);
        }
    }

    /**
     * Returns the underlying VideoPlayerEngine so that external listeners
     * can be attached for state tracking.
     */
    public VideoPlayerEngine getEngine() {
        return engine;
    }

    // ── Public API ──────────────────────────────────────────────────

    public void setVideoPath(String path) {
        if (engine == null) return;
        try {
            engine.setDataSource(getContext(), Uri.parse(path));
        } catch (IOException e) {
            IkLog.e(TAG, "setVideoPath failed", e);
        }
    }

    public void setDataSource(Uri uri) {
        if (engine == null) return;
        try {
            engine.setDataSource(getContext(), uri);
        } catch (IOException e) {
            IkLog.e(TAG, "setDataSource failed", e);
        }
    }

    public void play() { if (engine != null) engine.play(); }
    public void pause() { if (engine != null) engine.pause(); }
    public void seekTo(long ms) { if (engine != null) engine.seekTo(ms); }
    public void setVolume(float v) { if (engine != null) engine.setVolume(v); }

    public void addFilter(BaseVideoFilter filter) { if (engine != null) engine.addFilter(filter); }
    public void removeFilter(BaseVideoFilter filter) { if (engine != null) engine.removeFilter(filter); }
    public void clearFilters() { if (engine != null) engine.clearFilters(); }
    public List<BaseVideoFilter> getFilters() { return engine != null ? engine.getFilters() : null; }

    @SuppressWarnings("unchecked")
    public <T extends BaseVideoFilter> T findFilter(Class<T> type) {
        if (engine == null) return null;
        for (BaseVideoFilter f : engine.getFilters()) if (type.isInstance(f)) return (T) f;
        return null;
    }

    public void setSubtitleFile(String srtPath) { if (engine != null) engine.setSubtitleFile(srtPath); }
    public void setSubtitleEnabled(boolean enabled) { if (engine != null) engine.setSubtitleEnabled(enabled); }
    public void addVoiceOver(String path, float volume, long startOffsetMs) { if (engine != null) engine.addVoiceOver(path, volume, startOffsetMs); }
    public void removeVoiceOver() { if (engine != null) engine.removeVoiceOver(); }
    public void startVoiceRecording(String outputPath) { if (engine != null) engine.startVoiceRecording(outputPath); }
    public void stopVoiceRecording() { if (engine != null) engine.stopVoiceRecording(); }

    public void exportToFile(String outputPath, VideoExporter.ExportCallback callback) {
        if (engine != null) engine.exportToFile(outputPath, callback);
    }

    public Bitmap captureFrame() { return engine != null ? engine.captureFrame() : null; }
    public void setRotation(int degrees) { if (engine != null) engine.setRotation(degrees); }
    public void setMirror(boolean horizontal) { if (engine != null) engine.setMirror(horizontal); }
    public void setCropRect(RectF crop) { if (engine != null) engine.setCropRect(crop); }
    public void loadFilterGraph(String json) { if (engine != null) engine.loadFilterGraph(json); }
    public String getFilterGraphJson() { return engine != null ? engine.getFilterGraphJson() : null; }

    /**
     * Public method to release engine resources.
     * Call this from the fragment/activity instead of onDetachedFromWindow().
     */
    public void releaseView() {
        try {
            IkLog.d(TAG, "releaseView() called");
            if (engine != null) {
                engine.release();
            }
        } catch (Exception e) {
            IkLog.e(TAG, "Error releasing NovaVideoView", e);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (engine != null) engine.release();
    }
}