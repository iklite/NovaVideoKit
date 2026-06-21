package com.ikechi.studio.novavideo.filters;

import android.opengl.GLES20;

public class GlitchFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform float uStrength;\n" +
        "uniform float uSeed;\n" +
        "float rand(vec2 co) {\n" +
        "  return fract(sin(dot(co, vec2(12.9898,78.233))) * 43758.5453);\n" +
        "}\n" +
        "void main() {\n" +
        "  float offset = rand(vec2(floor(vTextureCoord.y * 100.0), uSeed)) * uStrength * 0.1;\n" +
        "  vec2 uv = vTextureCoord + vec2(offset, 0.0);\n" +
        "  gl_FragColor = texture2D(sTexture, uv);\n" +
        "}";
    private int strengthHandle, seedHandle;
    private float strength = 0.5f, seed = 1f;

    public GlitchFilter() { super(FRAG); }

    @Override
    public void prepare(int w, int h) {
        super.prepare(w, h);
        strengthHandle = GLES20.glGetUniformLocation(program, "uStrength");
        seedHandle = GLES20.glGetUniformLocation(program, "uSeed");
    }

    public void setStrength(float s) { strength = s; }
    public void setSeed(float s) { seed = s; }

    @Override
    public void apply(int tex, boolean oes, float[] mvp) {
        GLES20.glUseProgram(program);
        GLES20.glUniform1f(strengthHandle, strength);
        GLES20.glUniform1f(seedHandle, seed);
        super.apply(tex, oes, mvp);
    }
}