package com.ikechi.studio.novavideo.core;

public interface PlayerStateListener {
    void onRendererReady();
    void onDecoderReady();
    void onAudioReady();
    void onEngineReady();
    void onPlaybackStarted();
    void onFrameRendered(int frameCount);
    void onPlaybackPaused();
    void onPlaybackComplete();
    void onError(String component, String message);
    void onEngineReleased();
    /** Performance metrics: fps, java heap (MB), native heap (MB) */
    void onPerformanceMetrics(float fps, float javaHeapMB, float nativeHeapMB, int glTextureCount);
}