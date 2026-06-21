package com.ikechi.studio.novavideo.filters;

import android.opengl.GLES20;

public class EdgeDetectionFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform vec2 uTexelSize;\n" +
        "uniform float uThreshold;\n" +
        "void main() {\n" +
        "  vec3 tl = texture2D(sTexture, vTextureCoord + vec2(-uTexelSize.x, uTexelSize.y)).rgb;\n" +
        "  vec3 t  = texture2D(sTexture, vTextureCoord + vec2(0.0, uTexelSize.y)).rgb;\n" +
        "  vec3 tr = texture2D(sTexture, vTextureCoord + vec2(uTexelSize.x, uTexelSize.y)).rgb;\n" +
        "  vec3 l  = texture2D(sTexture, vTextureCoord + vec2(-uTexelSize.x, 0.0)).rgb;\n" +
        "  vec3 r  = texture2D(sTexture, vTextureCoord + vec2(uTexelSize.x, 0.0)).rgb;\n" +
        "  vec3 bl = texture2D(sTexture, vTextureCoord + vec2(-uTexelSize.x, -uTexelSize.y)).rgb;\n" +
        "  vec3 b  = texture2D(sTexture, vTextureCoord + vec2(0.0, -uTexelSize.y)).rgb;\n" +
        "  vec3 br = texture2D(sTexture, vTextureCoord + vec2(uTexelSize.x, -uTexelSize.y)).rgb;\n" +
        "  vec3 h = -tl - 2.0*t - tr + bl + 2.0*b + br;\n" +
        "  vec3 v = -tl - 2.0*l - bl + tr + 2.0*r + br;\n" +
        "  float mag = length(h) + length(v);\n" +
        "  vec3 edge = mag > uThreshold ? vec3(1.0) : vec3(0.0);\n" +
        "  gl_FragColor = vec4(edge, 1.0);\n" +
        "}";
    private int texelSizeHandle, thresholdHandle;
    private float threshold = 0.5f;

    public EdgeDetectionFilter() { super(FRAG); }

    @Override
    public void prepare(int w, int h) {
        super.prepare(w, h);
        texelSizeHandle = GLES20.glGetUniformLocation(program, "uTexelSize");
        thresholdHandle = GLES20.glGetUniformLocation(program, "uThreshold");
        GLES20.glUseProgram(program);
        GLES20.glUniform2f(texelSizeHandle, 1f/w, 1f/h);
    }

    public void setThreshold(float t) { threshold = t; }

    @Override
    public void apply(int tex, boolean oes, float[] mvp) {
        GLES20.glUseProgram(program);
        GLES20.glUniform1f(thresholdHandle, threshold);
        super.apply(tex, oes, mvp);
    }
}