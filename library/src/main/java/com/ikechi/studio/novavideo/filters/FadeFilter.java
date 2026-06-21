package com.ikechi.studio.novavideo.filters;

import android.opengl.GLES20;

public class FadeFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform float uAlpha;\n" +
        "void main() {\n" +
        "  vec4 c = texture2D(sTexture, vTextureCoord);\n" +
        "  gl_FragColor = vec4(c.rgb, c.a * uAlpha);\n" +
        "}";
    private int alphaHandle;
    private float alpha = 1f;

    public FadeFilter() { super(FRAG); }

    @Override
    public void prepare(int w, int h) {
        super.prepare(w, h);
        alphaHandle = GLES20.glGetUniformLocation(program, "uAlpha");
    }

    public void setAlpha(float a) { alpha = Math.max(0f, Math.min(1f, a)); }

    @Override
    public void apply(int tex, boolean oes, float[] mvp) {
        GLES20.glUseProgram(program);
        GLES20.glUniform1f(alphaHandle, alpha);
        super.apply(tex, oes, mvp);
    }
}