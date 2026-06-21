package com.ikechi.studio.novavideo.core;

public class PlayerClock {
    private long baseTimeUs = 0;
    private long offsetUs = 0;

    public void start() {
        baseTimeUs = System.nanoTime() / 1000;
        offsetUs = 0;
    }

    public void startFrom(long startUs) {
        baseTimeUs = System.nanoTime() / 1000;
        offsetUs = startUs;
    }

    public long getPositionUs() {
        return (System.nanoTime() / 1000) - baseTimeUs + offsetUs;
    }
}