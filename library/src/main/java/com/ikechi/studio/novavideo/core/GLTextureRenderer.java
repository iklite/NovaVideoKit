package com.ikechi.studio.novavideo.core;

import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.os.Debug;
import android.os.Handler;
import android.view.Surface;

import com.ikechi.studio.IkLog;
import com.ikechi.studio.novavideo.utils.ShaderUtils;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class GLTextureRenderer {
    private static final String TAG = "GLTextureRenderer";

    public interface RenderCallback {
        void onRenderStarted();
        void onFrameProcessed(int frameCount);
        void onRenderError(String message);
        void onRenderStopped();
        void onRendererReady();
        void onPerformanceMetrics(float fps, float javaHeapMB, float nativeHeapMB, int glTextureCount);
    }

    private final Handler handler;
    private final int videoWidth, videoHeight;
    private int viewportWidth, viewportHeight;

    private EGLDisplay eglDisplay;
    private EGLConfig eglConfig;
    private EGLContext eglContext;
    private EGLSurface eglSurface;

    private int videoTextureId;
    private SurfaceTexture decoderSurfaceTexture;
    private Surface decoderSurface;

    private int outputFbo = 0;
    private int outputTexture = 0;

    private RenderChain renderChain;
    private volatile boolean rendering = false;
    private volatile boolean eglInitialized = false;
    private volatile boolean surfaceReady = false;
    private volatile boolean texturesCreated = false;
    private volatile boolean released = false;

    private final float[] mvpMatrix = new float[16];
    private RenderCallback callback;
    private Thread renderThread;

    private SurfaceTexture pendingOutputSurface;
    private int pendingOutputWidth, pendingOutputHeight;

    private long lastMetricsTime = 0;
    private int framesSinceLastMetrics = 0;
    private float currentFps = 0f;

    private Runnable onDecoderSurfaceReadyListener;

    public GLTextureRenderer(Handler handler, int videoWidth, int videoHeight) {
        this.handler = handler;
        this.videoWidth = videoWidth;
        this.videoHeight = videoHeight;
        IkLog.d(TAG, "GLTextureRenderer created for " + videoWidth + "x" + videoHeight);
    }

    public void setRenderCallback(RenderCallback callback) {
        this.callback = callback;
    }

    public void setOnDecoderSurfaceReadyListener(Runnable listener) {
        this.onDecoderSurfaceReadyListener = listener;
    }

    public void init() {
        IkLog.d(TAG, "init() called on thread: " + Thread.currentThread().getName());
        if (released) {
            IkLog.w(TAG, "Already released");
            if (callback != null) callback.onRenderError("Already released");
            return;
        }
        if (eglInitialized) {
            IkLog.w(TAG, "Already initialized");
            return;
        }

        handler.post(() -> {
            try {
                eglInitialized = initEGL();
                if (eglInitialized) {
                    IkLog.d(TAG, "EGL initialized on handler thread");
                    createTextures();
                    if (pendingOutputSurface != null) {
                        IkLog.d(TAG, "Applying pending output surface after EGL init");
                        SurfaceTexture surface = pendingOutputSurface;
                        int w = pendingOutputWidth;
                        int h = pendingOutputHeight;
                        pendingOutputSurface = null;
                        createOutputSurface(surface, w, h);
                    }
                } else {
                    IkLog.e(TAG, "EGL initialization failed");
                    if (callback != null) callback.onRenderError("EGL initialization failed");
                }
            } catch (Exception e) {
                IkLog.e(TAG, "CRASH in init()", e);
                if (callback != null) callback.onRenderError("init: " + e.getMessage());
            }
        });
    }

    private boolean initEGL() {
        IkLog.d(TAG, "initEGL() started on thread: " + Thread.currentThread().getName());
        try {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
                IkLog.e(TAG, "EGL no display, error: " + EGL14.eglGetError());
                return false;
            }
            int[] version = new int[2];
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
                IkLog.e(TAG, "EGL initialize failed, error: " + EGL14.eglGetError());
                return false;
            }
            IkLog.d(TAG, "EGL version: " + version[0] + "." + version[1]);

            int[] attribList = {
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_NONE
            };
            EGLConfig[] configs = new EGLConfig[1];
            int[] numConfigs = new int[1];
            if (!EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] == 0) {
                IkLog.e(TAG, "EGL choose config failed, error: " + EGL14.eglGetError());
                return false;
            }
            eglConfig = configs[0];

            int[] ctxAttribs = {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE};
            eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0);
            if (eglContext == EGL14.EGL_NO_CONTEXT) {
                IkLog.e(TAG, "EGL create context failed, error: " + EGL14.eglGetError());
                return false;
            }
            IkLog.d(TAG, "EGL context created on handler thread");
            return true;
        } catch (Exception e) {
            IkLog.e(TAG, "Exception in initEGL", e);
            return false;
        }
    }

    private boolean takeContextOwnership() {
        IkLog.d(TAG, "takeContextOwnership() on thread: " + Thread.currentThread().getName());
        if (eglDisplay == null || eglContext == null) {
            IkLog.e(TAG, "Cannot take ownership – context not created");
            return false;
        }
        EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
        IkLog.d(TAG, "Context unbound from handler thread");

        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            int error = EGL14.eglGetError();
            IkLog.e(TAG, "Failed to bind context to render thread, error: " + error);
            return false;
        }
        IkLog.d(TAG, "Context bound to render thread successfully");
        return true;
    }

    private void checkFullReadiness() {
        boolean ready = eglInitialized && surfaceReady && texturesCreated;
        IkLog.d(TAG, "checkFullReadiness: eglInitialized=" + eglInitialized +
                ", surfaceReady=" + surfaceReady +
                ", texturesCreated=" + texturesCreated +
                ", ready=" + ready);
        if (ready) {
            IkLog.d(TAG, "FULLY READY: EGL + Surface + Textures");
            if (callback != null) callback.onRendererReady();
        }
    }

    private void createTextures() {
        if (!eglInitialized || released) return;
        handler.post(() -> {
            EGLSurface tempSurface = EGL14.EGL_NO_SURFACE;
            try {
                int[] surfaceAttribs = {EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE};
                tempSurface = EGL14.eglCreatePbufferSurface(eglDisplay, eglConfig, surfaceAttribs, 0);
                if (tempSurface == EGL14.EGL_NO_SURFACE) {
                    IkLog.e(TAG, "Failed to create pbuffer surface, error: " + EGL14.eglGetError());
                    if (callback != null) callback.onRenderError("PBuffer creation failed");
                    return;
                }
                if (!EGL14.eglMakeCurrent(eglDisplay, tempSurface, tempSurface, eglContext)) {
                    IkLog.e(TAG, "Failed to make pbuffer current, error: " + EGL14.eglGetError());
                    if (callback != null) callback.onRenderError("Make current failed");
                    return;
                }

                int[] tex = new int[1];
                GLES20.glGenTextures(1, tex, 0);
                videoTextureId = tex[0];
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTextureId);
                GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
                GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
                GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
                GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);

                decoderSurfaceTexture = new SurfaceTexture(videoTextureId);
                // We'll rely on polling, not callback, to avoid device-specific issues
                decoderSurface = new Surface(decoderSurfaceTexture);

                IkLog.d(TAG, "Decoder surface created");
                if (onDecoderSurfaceReadyListener != null) {
                    handler.post(onDecoderSurfaceReadyListener);
                }

                int[] fbo = new int[1];
                GLES20.glGenFramebuffers(1, fbo, 0);
                outputFbo = fbo[0];
                int[] texOut = new int[1];
                GLES20.glGenTextures(1, texOut, 0);
                outputTexture = texOut[0];
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, outputTexture);
                GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, videoWidth, videoHeight, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, outputFbo);
                GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, outputTexture, 0);
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);

                texturesCreated = true;
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                IkLog.d(TAG, "Textures created (video tex=" + videoTextureId + ")");
                checkFullReadiness();
            } catch (Exception e) {
                IkLog.e(TAG, "Error creating textures", e);
                if (callback != null) callback.onRenderError("createTextures: " + e.getMessage());
            } finally {
                if (tempSurface != null && tempSurface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(eglDisplay, tempSurface);
                }
            }
        });
    }

    private void createOutputSurface(SurfaceTexture surfaceTexture, int width, int height) {
        IkLog.d(TAG, "createOutputSurface called: " + width + "x" + height);
        try {
            EGLSurface dummySurface = EGL14.EGL_NO_SURFACE;
            int[] surfaceAttribs = {EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE};
            dummySurface = EGL14.eglCreatePbufferSurface(eglDisplay, eglConfig, surfaceAttribs, 0);
            EGL14.eglMakeCurrent(eglDisplay, dummySurface, dummySurface, eglContext);

            if (eglSurface != null) {
                EGL14.eglDestroySurface(eglDisplay, eglSurface);
            }
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig,
                    new Surface(surfaceTexture), new int[]{EGL14.EGL_NONE}, 0);
            if (eglSurface == EGL14.EGL_NO_SURFACE) {
                int error = EGL14.eglGetError();
                IkLog.e(TAG, "EGL create window surface failed, error: " + error);
                if (callback != null) callback.onRenderError("EGL create window surface failed: " + error);
                return;
            }
            surfaceReady = true;

            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            if (dummySurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, dummySurface);
            }
            IkLog.d(TAG, "Output surface created");
            checkFullReadiness();
        } catch (Exception e) {
            IkLog.e(TAG, "Error creating output surface", e);
            if (callback != null) callback.onRenderError("createOutputSurface: " + e.getMessage());
        }
    }

    public int getVideoTextureId() {
        return videoTextureId;
    }

    public Surface getDecoderSurface() {
        return decoderSurface;
    }

    public void attachSurfaceTexture() {
        if (decoderSurfaceTexture == null) {
            IkLog.w(TAG, "attachSurfaceTexture: decoderSurfaceTexture is null");
            return;
        }
        if (eglDisplay == null || eglContext == null || eglSurface == null) {
            IkLog.w(TAG, "attachSurfaceTexture: EGL not ready");
            return;
        }
        EGLContext prevCtx = EGL14.eglGetCurrentContext();
        EGLSurface prevDraw = EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW);
        EGLSurface prevRead = EGL14.eglGetCurrentSurface(EGL14.EGL_READ);
        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            IkLog.e(TAG, "attachSurfaceTexture: failed to make context current");
            return;
        }
        try {
            decoderSurfaceTexture.updateTexImage();
            IkLog.d(TAG, "attachSurfaceTexture: updateTexImage called successfully");
        } catch (Exception e) {
            IkLog.e(TAG, "attachSurfaceTexture: updateTexImage failed", e);
        }
        EGL14.eglMakeCurrent(eglDisplay, prevDraw, prevRead, prevCtx);
    }

    public void setRenderChain(RenderChain chain) {
        this.renderChain = chain;
        if (chain != null && videoWidth > 0 && videoHeight > 0) {
            chain.prepare(videoWidth, videoHeight);
        }
    }

    public void setViewport(int w, int h) {
        viewportWidth = w;
        viewportHeight = h;
    }

    public void setOutputSurface(SurfaceTexture surfaceTexture, int width, int height) {
        IkLog.d(TAG, "setOutputSurface called: " + width + "x" + height);
        if (released) return;
        this.viewportWidth = width;
        this.viewportHeight = height;

        if (!eglInitialized) {
            IkLog.w(TAG, "EGL not initialized, storing as pending");
            pendingOutputSurface = surfaceTexture;
            pendingOutputWidth = width;
            pendingOutputHeight = height;
            return;
        }
        createOutputSurface(surfaceTexture, width, height);
    }

    public boolean isReady() {
        return eglInitialized && surfaceReady && texturesCreated && !released;
    }

    public void startRendering() {
        IkLog.d(TAG, "startRendering called");
        if (rendering) return;
        if (!isReady()) {
            IkLog.w(TAG, "Renderer not ready");
            return;
        }
        rendering = true;
        lastMetricsTime = System.nanoTime();
        framesSinceLastMetrics = 0;
        renderThread = new Thread(this::renderLoop, "GLRenderLoop");
        renderThread.start();
        IkLog.d(TAG, "Render loop thread started");
    }

    private void renderLoop() {
        IkLog.d(TAG, "renderLoop entered on thread: " + Thread.currentThread().getName());

        if (!takeContextOwnership()) {
            IkLog.e(TAG, "Failed to take context ownership, aborting");
            if (callback != null) callback.onRenderError("Context transfer failed");
            return;
        }

        GLES20.glViewport(0, 0, viewportWidth, viewportHeight);
        android.opengl.Matrix.setIdentityM(mvpMatrix, 0);
        IkLog.d(TAG, "Viewport set, starting frame loop");

        if (callback != null) callback.onRenderStarted();

        final long targetFrameTimeNs = 16_666_666; // ~60 fps
        long lastFrameTime = System.nanoTime();

        while (rendering && !released) {
            // Update the SurfaceTexture (polling)
            try {
                if (decoderSurfaceTexture != null) {
                    decoderSurfaceTexture.updateTexImage();
                } else {
                    IkLog.w(TAG, "decoderSurfaceTexture is null");
                    try { Thread.sleep(10); } catch (InterruptedException e) { break; }
                    continue;
                }
            } catch (Exception e) {
                IkLog.e(TAG, "updateTexImage failed", e);
                if (callback != null) callback.onRenderError("updateTexImage: " + e.getMessage());
                break;
            }

            // Clear and draw
            try {
                GLES20.glClearColor(0, 0, 0, 1);
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            } catch (Exception e) {
                IkLog.e(TAG, "glClear failed", e);
                break;
            }

            try {
                if (renderChain != null && !renderChain.getFilters().isEmpty()) {
                    renderChain.render(videoTextureId, 0, mvpMatrix);
                } else {
                    ShaderUtils.renderOesTexture(videoTextureId, mvpMatrix);
                }
            } catch (Exception e) {
                IkLog.e(TAG, "Rendering failed", e);
                if (callback != null) callback.onRenderError("render: " + e.getMessage());
                break;
            }

            try {
                if (!EGL14.eglSwapBuffers(eglDisplay, eglSurface)) {
                    int error = EGL14.eglGetError();
                    IkLog.e(TAG, "eglSwapBuffers failed, error: " + error);
                    if (callback != null) callback.onRenderError("eglSwapBuffers error: " + error);
                    break;
                }
            } catch (Exception e) {
                IkLog.e(TAG, "eglSwapBuffers crashed", e);
                break;
            }

            framesSinceLastMetrics++;
            updatePerformanceMetrics();
            if (framesSinceLastMetrics % 30 == 0 && callback != null) {
                callback.onFrameProcessed(framesSinceLastMetrics);
            }

            // Frame rate limiting
            long now = System.nanoTime();
            long elapsed = now - lastFrameTime;
            long sleepNs = targetFrameTimeNs - elapsed;
            if (sleepNs > 0) {
                try {
                    Thread.sleep(sleepNs / 1_000_000, (int)(sleepNs % 1_000_000));
                } catch (InterruptedException e) {
                    break;
                }
            }
            lastFrameTime = System.nanoTime();
        }

        EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
        IkLog.d(TAG, "renderLoop exited after " + framesSinceLastMetrics + " frames");
        if (callback != null) callback.onRenderStopped();
    }

    private void updatePerformanceMetrics() {
        long now = System.nanoTime();
        long elapsedNs = now - lastMetricsTime;
        if (elapsedNs >= 1_000_000_000L) {
            currentFps = framesSinceLastMetrics * 1_000_000_000f / elapsedNs;
            Runtime runtime = Runtime.getRuntime();
            long javaUsed = runtime.totalMemory() - runtime.freeMemory();
            float javaHeapMB = javaUsed / (1024f * 1024f);
            float nativeHeapMB = Debug.getNativeHeapAllocatedSize() / (1024f * 1024f);
            int glTexCount = countGlTextures();
            IkLog.d(TAG, String.format("Metrics: %.1f fps | Java: %.1f MB | Native: %.1f MB | GL: %d",
                    currentFps, javaHeapMB, nativeHeapMB, glTexCount));
            if (callback != null) {
                callback.onPerformanceMetrics(currentFps, javaHeapMB, nativeHeapMB, glTexCount);
            }
            framesSinceLastMetrics = 0;
            lastMetricsTime = now;
        }
    }

    private int countGlTextures() {
        int count = 0;
        for (int i = 1; i <= 100; i++) {
            if (GLES20.glIsTexture(i)) count++;
        }
        return count;
    }

    public Bitmap captureFrame() {
        if (eglSurface == null || decoderSurfaceTexture == null || released) return null;
        EGLContext prevCtx = EGL14.eglGetCurrentContext();
        EGLSurface prevRead = EGL14.eglGetCurrentSurface(EGL14.EGL_READ);
        EGLSurface prevDraw = EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW);
        try {
            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) return null;
            decoderSurfaceTexture.updateTexImage();
            if (renderChain != null && !renderChain.getFilters().isEmpty()) {
                renderChain.render(videoTextureId, outputFbo, mvpMatrix);
            } else {
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, outputFbo);
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
                ShaderUtils.renderOesTexture(videoTextureId, mvpMatrix);
            }
            ByteBuffer buf = ByteBuffer.allocateDirect(videoWidth * videoHeight * 4);
            buf.order(ByteOrder.LITTLE_ENDIAN);
            GLES20.glReadPixels(0, 0, videoWidth, videoHeight, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf);
            buf.rewind();
            Bitmap bmp = Bitmap.createBitmap(videoWidth, videoHeight, Bitmap.Config.ARGB_8888);
            bmp.copyPixelsFromBuffer(buf);
            android.graphics.Matrix flip = new android.graphics.Matrix();
            flip.postScale(1, -1);
            return Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), flip, true);
        } catch (Exception e) {
            IkLog.e(TAG, "captureFrame failed", e);
            return null;
        } finally {
            EGL14.eglMakeCurrent(eglDisplay, prevRead, prevDraw, prevCtx);
        }
    }

    public EGLContext getEglContext() {
        return eglContext;
    }

    public EGLConfig getEglConfig() {
        return eglConfig;
    }

    public void stopRendering() {
        rendering = false;
        if (renderThread != null) {
            renderThread.interrupt();
            try { renderThread.join(500); } catch (InterruptedException ignored) {}
            renderThread = null;
        }
    }

    public void releaseSurface() {
        handler.post(() -> {
            if (eglSurface != null) {
                EGL14.eglDestroySurface(eglDisplay, eglSurface);
                eglSurface = null;
                surfaceReady = false;
            }
        });
    }

    public void release() {
        released = true;
        stopRendering();
        handler.post(() -> {
            releaseSurface();
            if (decoderSurface != null) {
                decoderSurface.release();
                decoderSurface = null;
            }
            if (decoderSurfaceTexture != null) {
                decoderSurfaceTexture.release();
                decoderSurfaceTexture = null;
            }
            if (eglContext != null) {
                EGL14.eglDestroyContext(eglDisplay, eglContext);
                eglContext = null;
                IkLog.d(TAG, "EGL context destroyed");
            }
            if (eglDisplay != null) {
                EGL14.eglTerminate(eglDisplay);
                eglDisplay = null;
            }
            eglInitialized = false;
            surfaceReady = false;
            texturesCreated = false;
        });
    }
}