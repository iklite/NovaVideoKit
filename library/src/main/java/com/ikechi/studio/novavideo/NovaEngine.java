package com.ikechi.studio.novavideo;

import com.ikechi.studio.novavideo.core.VideoPlayerEngine;

/**
 * Global access point to the shared VideoPlayerEngine.
 * NovaVideoView and all fragments use this to coordinate.
 */
public class NovaEngine {
    private static volatile NovaEngine instance;
    private VideoPlayerEngine engine;

    private NovaEngine() {}

    public static NovaEngine getInstance() {
        if (instance == null) {
            synchronized (NovaEngine.class) {
                if (instance == null) {
                    instance = new NovaEngine();
                }
            }
        }
        return instance;
    }

    public void setEngine(VideoPlayerEngine engine) {
        this.engine = engine;
    }

    public VideoPlayerEngine getEngine() {
        return engine;
    }

    public boolean hasEngine() {
        return engine != null;
    }
}