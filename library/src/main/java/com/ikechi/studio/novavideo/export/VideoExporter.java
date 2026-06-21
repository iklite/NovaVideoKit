package com.ikechi.studio.novavideo.export;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.opengl.GLES11Ext;
import android.view.Surface;

import com.ikechi.studio.IkLog;
import com.ikechi.studio.novavideo.core.VideoPlayerEngine;
import com.ikechi.studio.novavideo.core.RenderChain;
import com.ikechi.studio.novavideo.filters.BaseVideoFilter;

import java.nio.ByteBuffer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class VideoExporter {
    private static final String TAG = "VideoExporter";
    private static final String MIME_VIDEO = "video/avc";
    private static final String MIME_AUDIO = "audio/mp4a-latm";
    private static final int TIMEOUT_US = 10000;

    private final VideoPlayerEngine engine;
    private final EGLContext sharedContext;
    private final EGLConfig sharedConfig;
    private final Context appContext;
    private final Uri sourceUri;
    private final String outputPath;
    private final ExportCallback callback;
    private volatile boolean cancelled = false;

    private EGLDisplay eglDisplay;
    private EGLContext encoderCtx;
    private EGLSurface encoderSurface;

    public interface ExportCallback {
        void onProgress(int percent);
        void onComplete(String path);
        void onError(Exception e);
    }

    public VideoExporter(VideoPlayerEngine engine, EGLContext sharedContext,
                         Context appContext, Uri sourceUri,
                         String outputPath, ExportCallback callback) {
        this.engine = engine;
        this.sharedContext = sharedContext;
        this.sharedConfig = engine.getRenderer() != null ? engine.getRenderer().getEglConfig() : null;
        this.appContext = appContext;
        this.sourceUri = sourceUri;
        this.outputPath = outputPath;
        this.callback = callback;
    }

    public void start() {
        if (cancelled) {
            callback.onError(new IllegalStateException("Export already cancelled"));
            return;
        }

        try {
            engine.pause();

            MediaExtractor videoExtractor = engine.getVideoExtractor();
            if (videoExtractor == null) {
                throw new IllegalStateException("Video extractor not available");
            }

            videoExtractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
            int videoTrackIdx = engine.getVideoTrackIndex();
            MediaFormat inputFormat = videoExtractor.getTrackFormat(videoTrackIdx);
            int width = inputFormat.getInteger(MediaFormat.KEY_WIDTH);
            int height = inputFormat.getInteger(MediaFormat.KEY_HEIGHT);
            int frameRate = inputFormat.containsKey(MediaFormat.KEY_FRAME_RATE) ?
                    inputFormat.getInteger(MediaFormat.KEY_FRAME_RATE) : 30;
            long durationUs = 0;
            try { durationUs = inputFormat.getLong(MediaFormat.KEY_DURATION); } catch (Exception ignored) {}

            MediaFormat videoEncFmt = MediaFormat.createVideoFormat(MIME_VIDEO, width, height);
            videoEncFmt.setInteger(MediaFormat.KEY_BIT_RATE, 4000000);
            videoEncFmt.setInteger(MediaFormat.KEY_FRAME_RATE, frameRate);
            videoEncFmt.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
            videoEncFmt.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);

            MediaCodec videoEncoder = MediaCodec.createEncoderByType(MIME_VIDEO);
            videoEncoder.configure(videoEncFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            Surface encoderInputSurface = videoEncoder.createInputSurface();
            videoEncoder.start();

            MediaFormat audioEncFmt = MediaFormat.createAudioFormat(MIME_AUDIO, 44100, 2);
            audioEncFmt.setInteger(MediaFormat.KEY_BIT_RATE, 128000);
            MediaCodec audioEncoder = MediaCodec.createEncoderByType(MIME_AUDIO);
            audioEncoder.configure(audioEncFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            audioEncoder.start();

            MediaMuxer muxer = new MediaMuxer(outputPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            final int[] videoTrackIdxMux = {-1};
            final int[] audioTrackIdxMux = {-1};

            if (sharedContext == null || sharedContext == EGL14.EGL_NO_CONTEXT || sharedConfig == null) {
                throw new IllegalStateException("Invalid EGL shared context or config");
            }

            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
                throw new RuntimeException("Failed to get EGL display");
            }

            encoderCtx = EGL14.eglCreateContext(eglDisplay, sharedConfig, sharedContext,
                    new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
            if (encoderCtx == EGL14.EGL_NO_CONTEXT) {
                throw new RuntimeException("Failed to create EGL context, error: " + EGL14.eglGetError());
            }

            encoderSurface = EGL14.eglCreateWindowSurface(eglDisplay, sharedConfig, encoderInputSurface, new int[]{EGL14.EGL_NONE}, 0);
            if (encoderSurface == EGL14.EGL_NO_SURFACE) {
                throw new RuntimeException("Failed to create EGL surface, error: " + EGL14.eglGetError());
            }

            if (!EGL14.eglMakeCurrent(eglDisplay, encoderSurface, encoderSurface, encoderCtx)) {
                throw new RuntimeException("Failed to make EGL current, error: " + EGL14.eglGetError());
            }

            int[] decodeTexId = new int[1];
            GLES20.glGenTextures(1, decodeTexId, 0);
            int decoderTextureId = decodeTexId[0];
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, decoderTextureId);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            SurfaceTexture decoderSurfaceTexture = new SurfaceTexture(decoderTextureId);
            Surface decoderSurface = new Surface(decoderSurfaceTexture);

            MediaCodec videoDecoder = MediaCodec.createDecoderByType(
                    inputFormat.getString(MediaFormat.KEY_MIME));
            videoDecoder.configure(inputFormat, decoderSurface, null, 0);
            videoDecoder.start();

            final CountDownLatch frameLatch = new CountDownLatch(1);
            final AtomicBoolean frameReady = new AtomicBoolean(false);
            decoderSurfaceTexture.setOnFrameAvailableListener(st -> {
                frameReady.set(true);
                frameLatch.countDown();
            });

            RenderChain chain = new RenderChain();
            for (BaseVideoFilter f : engine.getRenderChain().getFilters()) {
                chain.add(f);
            }
            chain.prepare(width, height);

            float[] mvpMatrix = new float[16];
            android.opengl.Matrix.setIdentityM(mvpMatrix, 0);

            ByteBuffer[] decInputBufs = videoDecoder.getInputBuffers();
            MediaCodec.BufferInfo decInfo = new MediaCodec.BufferInfo();
            boolean videoInputEnded = false;

            while (!cancelled) {
                if (Thread.interrupted()) break;

                if (!videoInputEnded) {
                    int inIdx = videoDecoder.dequeueInputBuffer(TIMEOUT_US);
                    if (inIdx >= 0) {
                        ByteBuffer buf = decInputBufs[inIdx];
                        int size = videoExtractor.readSampleData(buf, 0);
                        if (size < 0) {
                            videoDecoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            videoInputEnded = true;
                        } else {
                            long pts = videoExtractor.getSampleTime();
                            videoDecoder.queueInputBuffer(inIdx, 0, size, pts, 0);
                            videoExtractor.advance();
                        }
                    }
                }

                if (!frameReady.get()) {
                    try { frameLatch.await(16, TimeUnit.MILLISECONDS); }
                    catch (InterruptedException e) { break; }
                }
                if (frameReady.get()) {
                    decoderSurfaceTexture.updateTexImage();
                    frameReady.set(false);
                    long framePtsUs = decoderSurfaceTexture.getTimestamp() / 1000;

                    EGL14.eglMakeCurrent(eglDisplay, encoderSurface, encoderSurface, encoderCtx);
                    GLES20.glViewport(0, 0, width, height);
                    GLES20.glClearColor(0, 0, 0, 1);
                    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
                    chain.render(decoderTextureId, 0, mvpMatrix);
                    EGL14.eglSwapBuffers(eglDisplay, encoderSurface);

                    if (durationUs > 0) {
                        int progress = (int) (framePtsUs * 100 / durationUs);
                        callback.onProgress(Math.min(progress, 100));
                    }
                }

                drainEncoder(videoEncoder, muxer, videoTrackIdxMux, false);
                if (videoInputEnded && !frameReady.get()) break;
            }

            videoEncoder.signalEndOfInputStream();
            drainEncoder(videoEncoder, muxer, videoTrackIdxMux, true);

            processAudio(muxer, audioTrackIdxMux, audioEncoder, durationUs);

            cleanup();
            callback.onComplete(outputPath);
        } catch (Exception e) {
            cleanup();
            callback.onError(e);
        }
    }

    private void cleanup() {
        try {
            if (encoderSurface != null && encoderSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, encoderSurface);
                encoderSurface = null;
            }
            if (encoderCtx != null && encoderCtx != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglDestroyContext(eglDisplay, encoderCtx);
                encoderCtx = null;
            }
            if (eglDisplay != null) {
                EGL14.eglTerminate(eglDisplay);
                eglDisplay = null;
            }
        } catch (Exception e) {
            IkLog.e(TAG, "Error during cleanup", e);
        }
    }

    private void drainEncoder(MediaCodec encoder, MediaMuxer muxer, int[] trackIdxHolder, boolean endOfStream) {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        while (!cancelled) {
            int outIdx = encoder.dequeueOutputBuffer(info, TIMEOUT_US);
            if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (trackIdxHolder[0] == -1) {
                    MediaFormat fmt = encoder.getOutputFormat();
                    trackIdxHolder[0] = muxer.addTrack(fmt);
                    muxer.start();
                }
            } else if (outIdx >= 0) {
                ByteBuffer buf = encoder.getOutputBuffer(outIdx);
                if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                    encoder.releaseOutputBuffer(outIdx, false);
                    continue;
                }
                if (info.size > 0 && trackIdxHolder[0] >= 0) {
                    muxer.writeSampleData(trackIdxHolder[0], buf, info);
                }
                encoder.releaseOutputBuffer(outIdx, false);
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
            } else {
                break;
            }
        }
    }

    private void processAudio(MediaMuxer muxer, int[] trackIdxHolder, MediaCodec audioEncoder, long durationUs) {
        if (cancelled) return;

        try {
            MediaExtractor audioExtractor = new MediaExtractor();
            audioExtractor.setDataSource(appContext, sourceUri, null);
            int audioTrackIdx = -1;
            for (int i = 0; i < audioExtractor.getTrackCount(); i++) {
                MediaFormat fmt = audioExtractor.getTrackFormat(i);
                if (fmt.getString(MediaFormat.KEY_MIME).startsWith("audio/")) {
                    audioTrackIdx = i;
                    break;
                }
            }
            if (audioTrackIdx < 0) {
                audioExtractor.release();
                return;
            }
            audioExtractor.selectTrack(audioTrackIdx);
            MediaFormat inputAudioFmt = audioExtractor.getTrackFormat(audioTrackIdx);
            MediaCodec audioDecoder = MediaCodec.createDecoderByType(
                    inputAudioFmt.getString(MediaFormat.KEY_MIME));
            audioDecoder.configure(inputAudioFmt, null, null, 0);
            audioDecoder.start();

            ByteBuffer[] decInBufs = audioDecoder.getInputBuffers();
            ByteBuffer[] decOutBufs = audioDecoder.getOutputBuffers();
            MediaCodec.BufferInfo decInfo = new MediaCodec.BufferInfo();
            boolean inputEnded = false;

            while (!cancelled && !inputEnded) {
                if (Thread.interrupted()) break;

                int inIdx = audioDecoder.dequeueInputBuffer(TIMEOUT_US);
                if (inIdx >= 0) {
                    ByteBuffer buf = decInBufs[inIdx];
                    int size = audioExtractor.readSampleData(buf, 0);
                    if (size < 0) {
                        audioDecoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        inputEnded = true;
                    } else {
                        long pts = audioExtractor.getSampleTime();
                        audioDecoder.queueInputBuffer(inIdx, 0, size, pts, 0);
                        audioExtractor.advance();
                    }
                }

                int outIdx = audioDecoder.dequeueOutputBuffer(decInfo, TIMEOUT_US);
                if (outIdx >= 0) {
                    ByteBuffer rawBuf = decOutBufs[outIdx];
                    if (decInfo.size > 0) {
                        feedToEncoder(rawBuf, decInfo, audioEncoder, muxer, trackIdxHolder);
                    }
                    audioDecoder.releaseOutputBuffer(outIdx, false);
                    if ((decInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                }
            }

            audioDecoder.stop();
            audioDecoder.release();
            audioExtractor.release();

            audioEncoder.signalEndOfInputStream();
            drainEncoder(audioEncoder, muxer, trackIdxHolder, true);
        } catch (Exception e) {
            IkLog.e(TAG, "Audio export failed", e);
        }
    }

    private void feedToEncoder(ByteBuffer pcmBuffer, MediaCodec.BufferInfo inputInfo,
                               MediaCodec audioEncoder, MediaMuxer muxer, int[] trackIdxHolder) {
        int inIdx = audioEncoder.dequeueInputBuffer(TIMEOUT_US);
        if (inIdx >= 0) {
            ByteBuffer encIn = audioEncoder.getInputBuffer(inIdx);
            encIn.clear();
            pcmBuffer.rewind();
            encIn.put(pcmBuffer);
            audioEncoder.queueInputBuffer(inIdx, 0, inputInfo.size, inputInfo.presentationTimeUs, 0);
        }
        drainEncoder(audioEncoder, muxer, trackIdxHolder, false);
    }

    public void cancel() {
        cancelled = true;
        if (encoderSurface != null) {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
        }
    }
}