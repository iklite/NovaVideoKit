package com.ikechi.studio.novavideo.filters;

import android.opengl.GLES20;

public class VignetteFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform float uSize;\n" +
        "uniform float uDarkness;\n" +
        "void main() {\n" +
        "  vec4 c = texture2D(sTexture, vTextureCoord);\n" +
        "  vec2 d = vTextureCoord - 0.5;\n" +
        "  float dist = length(d) * 1.414;\n" +
        "  float vignette = smoothstep(uSize, uSize*0.8, dist);\n" +
        "  c.rgb *= (1.0 - vignette * uDarkness);\n" +
        "  gl_FragColor = c;\n" +
        "}";
    private int sizeHandle, darkHandle;
    private float size = 0.8f, darkness = 0.6f;

    public VignetteFilter() { super(FRAG); }

    @Override
    public void prepare(int w, int h) {
        super.prepare(w, h);
        sizeHandle = GLES20.glGetUniformLocation(program, "uSize");
        darkHandle = GLES20.glGetUniformLocation(program, "uDarkness");
    }

    public void setSize(float s) { size = Math.max(0f, Math.min(1f, s)); }
    public void setDarkness(float d) { darkness = Math.max(0f, Math.min(1f, d)); }

    @Override
    public void apply(int tex, boolean oes, float[] mvp) {
        GLES20.glUseProgram(program);
        GLES20.glUniform1f(sizeHandle, size);
        GLES20.glUniform1f(darkHandle, darkness);
        super.apply(tex, oes, mvp);
    }
}