package com.ikechi.studio.novavideo.core;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.opengl.EGL14;
import android.opengl.EGLContext;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Surface;

import com.ikechi.studio.IkLog;
import com.ikechi.studio.novavideo.audio.AudioEngine;
import com.ikechi.studio.novavideo.export.VideoExporter;
import com.ikechi.studio.novavideo.filters.*;
import com.ikechi.studio.novavideo.graph.ShaderGraph;
import com.ikechi.studio.novavideo.subtitle.SubtitleParser;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;

public class VideoPlayerEngine {
    private static final String TAG = "VideoPlayerEngine";

    private Context appContext;
    private Uri sourceUri;

    private MediaExtractor videoExtractor;
    private MediaCodec videoDecoder;
    private int videoTrackIndex = -1;
    private int videoWidth, videoHeight;

    private HandlerThread renderThread;
    private Handler renderHandler;
    private GLTextureRenderer renderer;
    private RenderChain renderChain = new RenderChain();

    private AudioEngine audioEngine;

    private SubtitleParser subtitleParser;
    private SubtitleOverlayFilter subtitleFilter;
    private boolean subtitleEnabled = true;

    private volatile boolean isPlaying = false;
    private volatile boolean prepared = false;
    private volatile boolean decoderError = false;
    private volatile boolean rendererReady = false;
    private volatile boolean audioReady = false;
    private volatile boolean released = false;
    private final PlayerClock clock = new PlayerClock();

    private RotateFilter rotateFilter;
    private MirrorFilter mirrorFilter;
    private CropFilter cropFilter;

    private SurfaceTexture pendingSurface;
    private int pendingSurfaceWidth, pendingSurfaceHeight;

    private PlayerStateListener stateListener;

    private Thread videoDecodeThread;
    private final Object decodeLock = new Object();

    private boolean decoderSurfaceReady = false;

    public VideoPlayerEngine() {
        IkLog.d(TAG, "VideoPlayerEngine constructor called");
    }

    public void setPlayerStateListener(PlayerStateListener listener) {
        this.stateListener = listener;
    }

    private void notifyRendererReady() {
        rendererReady = true;
        IkLog.d(TAG, "Renderer ready");
        if (stateListener != null) stateListener.onRendererReady();
        checkEngineReady();
    }

    private void notifyDecoderReady() {
        IkLog.d(TAG, "Decoder ready");
        if (stateListener != null) stateListener.onDecoderReady();
        checkEngineReady();
    }

    private void notifyAudioReady() {
        audioReady = true;
        IkLog.d(TAG, "Audio ready");
        if (stateListener != null) stateListener.onAudioReady();
        checkEngineReady();
    }

    private void checkEngineReady() {
        if (rendererReady && prepared && audioReady && !released) {
            IkLog.d(TAG, "ENGINE FULLY READY");
            if (stateListener != null) stateListener.onEngineReady();
        }
    }

    public void setDataSource(Context context, Uri uri) throws IOException {
        IkLog.d(TAG, "setDataSource called, URI: " + uri);
        if (released) {
            throw new IOException("Engine already released");
        }

        try {
            this.appContext = context.getApplicationContext();
            this.sourceUri = uri;

            videoExtractor = new MediaExtractor();
            videoExtractor.setDataSource(context, uri, null);
            IkLog.d(TAG, "MediaExtractor created");

            videoTrackIndex = -1;
            for (int i = 0; i < videoExtractor.getTrackCount(); i++) {
                MediaFormat fmt = videoExtractor.getTrackFormat(i);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("video/")) {
                    videoTrackIndex = i;
                    break;
                }
            }
            if (videoTrackIndex < 0) {
                IkLog.e(TAG, "No video track found");
                throw new IOException("No video track found");
            }
            videoExtractor.selectTrack(videoTrackIndex);
            MediaFormat fmt = videoExtractor.getTrackFormat(videoTrackIndex);
            videoWidth = fmt.getInteger(MediaFormat.KEY_WIDTH);
            videoHeight = fmt.getInteger(MediaFormat.KEY_HEIGHT);
            long durationUs = fmt.containsKey(MediaFormat.KEY_DURATION) ? fmt.getLong(MediaFormat.KEY_DURATION) : 0;
            IkLog.d(TAG, "Video size: " + videoWidth + "x" + videoHeight + ", duration: " + durationUs + "us");

            audioEngine = new AudioEngine(context, uri);
            audioEngine.setAudioReadyListener(this::notifyAudioReady);
            audioEngine.prepare();
            IkLog.d(TAG, "AudioEngine created and prepared");

            if (pendingSurface != null) {
                IkLog.d(TAG, "Pending surface found, setting up renderer now");
                SurfaceTexture surface = pendingSurface;
                int w = pendingSurfaceWidth;
                int h = pendingSurfaceHeight;
                pendingSurface = null;
                setSurfaceTexture(surface, w, h);
            }
            IkLog.d(TAG, "setDataSource completed successfully");
        } catch (Exception e) {
            IkLog.e(TAG, "setDataSource failed", e);
            if (stateListener != null) stateListener.onError("setDataSource", e.getMessage());
            throw e;
        }
    }

    public Context getAppContext() { return appContext; }
    public Uri getSourceUri() { return sourceUri; }

    public void setSurfaceTexture(SurfaceTexture surfaceTexture, int width, int height) {
        IkLog.d(TAG, "setSurfaceTexture called: " + width + "x" + height);
        if (released) {
            IkLog.w(TAG, "Engine released, ignoring surface");
            return;
        }

        if (videoWidth <= 0 || videoHeight <= 0) {
            IkLog.d(TAG, "Video dimensions unknown, deferring renderer creation");
            pendingSurface = surfaceTexture;
            pendingSurfaceWidth = width;
            pendingSurfaceHeight = height;
            return;
        }

        try {
            startRenderThreadIfNeeded();
            renderHandler.post(() -> {
                try {
                    renderer.setOutputSurface(surfaceTexture, width, height);
                    if (decoderSurfaceReady && !prepared && !decoderError) {
                        prepareDecoder();
                    }
                } catch (Exception e) {
                    IkLog.e(TAG, "Error in setSurfaceTexture renderHandler", e);
                }
            });
        } catch (Exception e) {
            IkLog.e(TAG, "setSurfaceTexture failed", e);
        }
    }

    public void setSurfaceSize(int width, int height) {
        IkLog.d(TAG, "setSurfaceSize: " + width + "x" + height);
        if (renderer != null && renderHandler != null) {
            renderHandler.post(() -> {
                try {
                    renderer.setViewport(width, height);
                } catch (Exception e) {
                    IkLog.e(TAG, "Error in setSurfaceSize", e);
                }
            });
        }
    }

    public void releaseSurface() {
        IkLog.d(TAG, "releaseSurface called");
        if (renderer != null && renderHandler != null) {
            renderHandler.post(() -> {
                try {
                    renderer.releaseSurface();
                } catch (Exception e) {
                    IkLog.e(TAG, "Error in releaseSurface", e);
                }
            });
        }
    }

    private void startRenderThreadIfNeeded() {
        if (renderThread != null) {
            IkLog.d(TAG, "Render thread already exists");
            return;
        }
        IkLog.d(TAG, "Starting render thread for " + videoWidth + "x" + videoHeight);
        try {
            renderThread = new HandlerThread("NovaRender");
            renderThread.start();
            renderHandler = new Handler(renderThread.getLooper());
            renderer = new GLTextureRenderer(renderHandler, videoWidth, videoHeight);
            renderer.setRenderChain(renderChain);

            renderer.setOnDecoderSurfaceReadyListener(() -> {
                IkLog.d(TAG, "Decoder surface ready callback received");
                decoderSurfaceReady = true;
                if (!prepared && !decoderError && renderer != null) {
                    prepareDecoder();
                }
            });

            renderer.setRenderCallback(new GLTextureRenderer.RenderCallback() {
                @Override
                public void onRendererReady() {
                    IkLog.d(TAG, "onRendererReady callback received");
                    notifyRendererReady();
                }
                @Override
                public void onRenderStarted() {
                    IkLog.d(TAG, "RENDER: Loop started");
                    if (stateListener != null) stateListener.onPlaybackStarted();
                }
                @Override
                public void onFrameProcessed(int count) {
                    if (stateListener != null) stateListener.onFrameRendered(count);
                }
                @Override
                public void onRenderError(String msg) {
                    IkLog.e(TAG, "RENDER ERROR: " + msg);
                    if (stateListener != null) stateListener.onError("Renderer", msg);
                }
                @Override
                public void onRenderStopped() {
                    IkLog.d(TAG, "RENDER: Loop stopped");
                }
                @Override
                public void onPerformanceMetrics(float fps, float javaHeapMB, float nativeHeapMB, int glTexCount) {}
            });

            renderHandler.post(() -> {
                try {
                    renderer.init();
                    IkLog.d(TAG, "GLTextureRenderer initialized");
                } catch (Exception e) {
                    IkLog.e(TAG, "GLTextureRenderer init failed", e);
                }
            });
            IkLog.d(TAG, "Render thread created successfully");
        } catch (Exception e) {
            IkLog.e(TAG, "Failed to start render thread", e);
        }
    }

    private void prepareDecoder() {
        IkLog.d(TAG, "prepareDecoder called");
        if (prepared) {
            IkLog.d(TAG, "Decoder already prepared");
            return;
        }
        if (videoExtractor == null) {
            IkLog.w(TAG, "prepareDecoder: videoExtractor is null");
            return;
        }
        if (decoderError) {
            IkLog.w(TAG, "prepareDecoder: previous decoder error, not retrying");
            return;
        }
        if (renderer == null) {
            IkLog.w(TAG, "prepareDecoder: renderer is null");
            return;
        }

        try {
            Surface decoderSurface = renderer.getDecoderSurface();
            if (decoderSurface == null) {
                IkLog.w(TAG, "Renderer decoder surface is null - waiting");
                return;
            }

            renderer.attachSurfaceTexture();
            IkLog.d(TAG, "SurfaceTexture attached to GL context");

            MediaFormat fmt = videoExtractor.getTrackFormat(videoTrackIndex);
            String mime = fmt.getString(MediaFormat.KEY_MIME);
            IkLog.d(TAG, "Creating decoder for: " + mime);
            videoDecoder = MediaCodec.createDecoderByType(mime);
            videoDecoder.configure(fmt, decoderSurface, null, 0);
            videoDecoder.start();
            prepared = true;
            decoderError = false;
            IkLog.d(TAG, "Video decoder prepared successfully");
            notifyDecoderReady();
        } catch (Exception e) {
            decoderError = true;
            prepared = false;
            IkLog.e(TAG, "Failed to prepare video decoder", e);
            if (stateListener != null) stateListener.onError("Decoder", e.getMessage());
        }
    }

    public boolean isReady() {
        boolean ready = prepared && !decoderError && rendererReady && audioReady && !released;
        IkLog.d(TAG, "isReady: " + ready + " (prepared=" + prepared + ", decoderError=" + decoderError +
                ", rendererReady=" + rendererReady + ", audioReady=" + audioReady + ")");
        return ready;
    }

    public void play() {
        IkLog.d(TAG, "play() called");
        if (released) {
            IkLog.w(TAG, "Engine released, cannot play");
            return;
        }
        if (!isReady()) {
            IkLog.w(TAG, "Engine not ready to play");
            if (stateListener != null) stateListener.onError("play()", "Engine not ready");
            return;
        }

        try {
            isPlaying = true;
            clock.start();

            if (renderer != null) {
                renderer.startRendering();
            }

            synchronized (decodeLock) {
                videoDecodeThread = new Thread(this::videoDecodeLoop, "VideoDecode");
                videoDecodeThread.start();
            }

            if (audioEngine != null) {
                audioEngine.play();
            }

            IkLog.d(TAG, "play() completed successfully");
        } catch (Exception e) {
            isPlaying = false;
            IkLog.e(TAG, "CRASH during play()", e);
            if (stateListener != null) stateListener.onError("play()", e.getMessage());
        }
    }

    public void pause() {
        IkLog.d(TAG, "pause() called");
        if (released) return;

        try {
            isPlaying = false;
            if (audioEngine != null) audioEngine.pause();
            if (renderer != null) renderer.stopRendering();
            synchronized (decodeLock) {
                if (videoDecodeThread != null) {
                    videoDecodeThread.interrupt();
                    try { videoDecodeThread.join(500); } catch (InterruptedException ignored) {}
                    videoDecodeThread = null;
                }
            }
            if (stateListener != null) stateListener.onPlaybackPaused();
        } catch (Exception e) {
            IkLog.e(TAG, "Error during pause()", e);
        }
    }

    public void seekTo(long positionMs) {
        IkLog.d(TAG, "seekTo: " + positionMs + "ms");
        if (released) return;
        if (!isReady()) {
            IkLog.w(TAG, "seekTo: engine not ready");
            return;
        }
        try {
            boolean wasPlaying = isPlaying;
            if (isPlaying) pause();

            synchronized (decodeLock) {
                if (videoExtractor != null) {
                    videoExtractor.seekTo(positionMs * 1000, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                }
                if (videoDecoder != null) {
                    videoDecoder.flush();
                }
            }

            if (audioEngine != null) audioEngine.seekTo(positionMs);
            clock.startFrom(positionMs * 1000);

            if (wasPlaying) play();
        } catch (Exception e) {
            IkLog.e(TAG, "Error during seekTo", e);
        }
    }

    private void videoDecodeLoop() {
        IkLog.d(TAG, "videoDecodeLoop started");
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        try {
            while (isPlaying && !released && videoDecoder != null) {
                int inIdx = videoDecoder.dequeueInputBuffer(10000);
                if (inIdx >= 0) {
                    ByteBuffer buf = videoDecoder.getInputBuffer(inIdx);
                    if (buf != null) {
                        int size = videoExtractor.readSampleData(buf, 0);
                        if (size >= 0) {
                            long pts = videoExtractor.getSampleTime();
                            videoDecoder.queueInputBuffer(inIdx, 0, size, pts, 0);
                            videoExtractor.advance();
                        } else {
                            videoDecoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            IkLog.d(TAG, "Video input EOS queued");
                        }
                    }
                }

                int outIdx = videoDecoder.dequeueOutputBuffer(info, 10000);
                if (outIdx >= 0) {
                    videoDecoder.releaseOutputBuffer(outIdx, false);
                    IkLog.d(TAG, "Output buffer released, presentationTimeUs=" + info.presentationTimeUs);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        IkLog.d(TAG, "Video output EOS received");
                        break;
                    }
                } else if (outIdx == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED) {
                    IkLog.d(TAG, "Output buffers changed");
                } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat newFormat = videoDecoder.getOutputFormat();
                    IkLog.d(TAG, "Output format changed: " + newFormat);
                }
            }
            IkLog.d(TAG, "videoDecodeLoop ended");
            if (stateListener != null) stateListener.onPlaybackComplete();
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH in videoDecodeLoop", e);
            if (stateListener != null) stateListener.onError("videoDecodeLoop", e.getMessage());
        }
    }

    public long getCurrentPositionUs() { return clock.getPositionUs(); }

    public void setVolume(float vol) {
        if (audioEngine != null) audioEngine.setVolume(vol);
    }

    public void addFilter(BaseVideoFilter filter) {
        if (filter == null || released) return;
        renderChain.add(filter);
    }

    public void removeFilter(BaseVideoFilter filter) {
        if (filter == null || released) return;
        renderChain.remove(filter);
    }

    public void clearFilters() {
        if (released) return;
        renderChain.clear();
    }

    public List<BaseVideoFilter> getFilters() { return renderChain.getFilters(); }

    public <T extends BaseVideoFilter> T findFilter(Class<T> type) {
        if (released) return null;
        for (BaseVideoFilter f : renderChain.getFilters()) if (type.isInstance(f)) return (T) f;
        return null;
    }

    public void setSubtitleFile(String srtPath) {
        if (released) return;
        try {
            subtitleParser = new SubtitleParser(srtPath);
            if (subtitleFilter == null) {
                subtitleFilter = new SubtitleOverlayFilter(subtitleParser, this);
                renderChain.add(subtitleFilter);
            } else {
                subtitleFilter.setSubtitleParser(subtitleParser);
            }
        } catch (Exception e) {
            IkLog.e(TAG, "Failed to set subtitle file", e);
        }
    }

    public void setSubtitleEnabled(boolean enabled) {
        subtitleEnabled = enabled;
        if (subtitleFilter != null) subtitleFilter.setEnabled(enabled);
    }

    public void addVoiceOver(String path, float volume, long startOffsetMs) {
        if (released) return;
        if (audioEngine != null) audioEngine.addVoiceOver(path, volume, startOffsetMs);
    }

    public void removeVoiceOver() {
        if (released) return;
        if (audioEngine != null) audioEngine.removeVoiceOver();
    }

    public void startVoiceRecording(String outputPath) {
        if (released) return;
        if (audioEngine != null) audioEngine.startRecording(outputPath);
    }

    public void stopVoiceRecording() {
        if (released) return;
        if (audioEngine != null) audioEngine.stopRecording();
    }

    public void setRotation(int degrees) {
        if (released) return;
        if (rotateFilter == null) {
            rotateFilter = new RotateFilter();
            renderChain.add(0, rotateFilter);
        }
        rotateFilter.setAngle(degrees);
    }

    public void setMirror(boolean horizontal) {
        if (released) return;
        if (mirrorFilter == null) {
            mirrorFilter = new MirrorFilter();
            renderChain.add(0, mirrorFilter);
        }
        mirrorFilter.setHorizontal(horizontal);
    }

    public void setCropRect(RectF crop) {
        if (released) return;
        if (cropFilter == null) {
            cropFilter = new CropFilter();
            renderChain.add(0, cropFilter);
        }
        cropFilter.setCropRect(crop.left, crop.top, crop.right, crop.bottom);
    }

    public void loadFilterGraph(String json) {
        if (released) return;
        renderChain.clear();
        ShaderGraph.load(json, renderChain);
    }

    public String getFilterGraphJson() {
        if (released) return "";
        return ShaderGraph.save(renderChain);
    }

    public void exportToFile(String outputPath, VideoExporter.ExportCallback callback) {
        if (released) {
            callback.onError(new IllegalStateException("Engine released"));
            return;
        }
        if (!isReady()) {
            callback.onError(new IllegalStateException("Engine not ready"));
            return;
        }
        try {
            EGLContext ctx = renderer.getEglContext();
            if (ctx == EGL14.EGL_NO_CONTEXT) {
                callback.onError(new IllegalStateException("EGL context not available"));
                return;
            }
            VideoExporter exporter = new VideoExporter(this, ctx, appContext, sourceUri, outputPath, callback);
            new Thread(exporter::start).start();
        } catch (Exception e) {
            IkLog.e(TAG, "Failed to start export", e);
            callback.onError(e);
        }
    }

    public Bitmap captureFrame() {
        if (released) return null;
        return renderer != null ? renderer.captureFrame() : null;
    }

    public Surface getDecoderSurface() {
        return renderer != null ? renderer.getDecoderSurface() : null;
    }

    public void release() {
        IkLog.d(TAG, "release() called");
        if (released) {
            IkLog.w(TAG, "Already released");
            return;
        }
        released = true;

        try {
            isPlaying = false;
            pause();

            if (videoDecoder != null) {
                try { videoDecoder.stop(); } catch (Exception ignored) {}
                try { videoDecoder.release(); } catch (Exception ignored) {}
                videoDecoder = null;
            }

            if (videoExtractor != null) {
                try { videoExtractor.release(); } catch (Exception ignored) {}
                videoExtractor = null;
            }

            if (renderer != null) {
                renderer.release();
                renderer = null;
            }

            if (renderThread != null) {
                renderThread.quitSafely();
                renderThread = null;
                renderHandler = null;
            }

            if (audioEngine != null) {
                audioEngine.release();
                audioEngine = null;
            }

            prepared = false;
            rendererReady = false;
            audioReady = false;
            decoderError = false;
            decoderSurfaceReady = false;

            if (stateListener != null) stateListener.onEngineReleased();
        } catch (Exception e) {
            IkLog.e(TAG, "Error during release()", e);
        }
    }

    public MediaExtractor getVideoExtractor() { return videoExtractor; }
    public int getVideoTrackIndex() { return videoTrackIndex; }
    public int getVideoWidth() { return videoWidth; }
    public int getVideoHeight() { return videoHeight; }
    public AudioEngine getAudioEngine() { return audioEngine; }
    public RenderChain getRenderChain() { return renderChain; }
    public SubtitleParser getSubtitleParser() { return subtitleParser; }
    public GLTextureRenderer getRenderer() { return renderer; }
}