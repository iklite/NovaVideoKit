package com.ikechi.studio.novareel.audio;

public class SimpleFFT {
    private final int n;
    private final float[] cos;
    private final float[] sin;

    public SimpleFFT(int size) {
        this.n = size;
        cos = new float[n / 2];
        sin = new float[n / 2];
        for (int i = 0; i < n / 2; i++) {
            double angle = -2.0 * Math.PI * i / n;
            cos[i] = (float) Math.cos(angle);
            sin[i] = (float) Math.sin(angle);
        }
    }

    public void fft(float[] data) {
        int nn = n;
        int j = 0;
        for (int i = 0; i < nn - 1; i++) {
            if (i < j) {
                float tmp = data[i];
                data[i] = data[j];
                data[j] = tmp;
            }
            int k = nn >> 1;
            while (k <= j) {
                j -= k;
                k >>= 1;
            }
            j += k;
        }
        for (int len = 2; len <= nn; len <<= 1) {
            int half = len >> 1;
            for (int i = 0; i < nn; i += len) {
                for (int k = 0; k < half; k++) {
                    int idx = k * nn / len;
                    float c = cos[idx];
                    float s = sin[idx];
                    int i1 = i + k;
                    int i2 = i1 + half;
                    float re1 = data[i1];
                    float im1 = data[i1 + 1];
                    float re2 = data[i2];
                    float im2 = data[i2 + 1];
                    float tre = re2 * c - im2 * s;
                    float tim = re2 * s + im2 * c;
                    data[i1] = re1 + tre;
                    data[i1 + 1] = im1 + tim;
                    data[i2] = re1 - tre;
                    data[i2 + 1] = im1 - tim;
                }
            }
        }
    }

    public void magnitude(float[] fftData, float[] outMag) {
        for (int i = 0; i < n / 2; i++) {
            float re = fftData[2 * i];
            float im = fftData[2 * i + 1];
            outMag[i] = (float) Math.sqrt(re * re + im * im);
        }
    }
}