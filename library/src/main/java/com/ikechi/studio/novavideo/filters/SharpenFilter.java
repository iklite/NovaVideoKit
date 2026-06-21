package com.ikechi.studio.novavideo.filters;

import android.opengl.GLES20;

public class SharpenFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform vec2 uTexelSize;\n" +
        "uniform float uAmount;\n" +
        "void main() {\n" +
        "  vec4 center = texture2D(sTexture, vTextureCoord);\n" +
        "  vec4 left   = texture2D(sTexture, vTextureCoord - vec2(uTexelSize.x, 0));\n" +
        "  vec4 right  = texture2D(sTexture, vTextureCoord + vec2(uTexelSize.x, 0));\n" +
        "  vec4 top    = texture2D(sTexture, vTextureCoord - vec2(0, uTexelSize.y));\n" +
        "  vec4 bottom = texture2D(sTexture, vTextureCoord + vec2(0, uTexelSize.y));\n" +
        "  vec4 sharp = center * (1.0 + 4.0 * uAmount) - (left + right + top + bottom) * uAmount;\n" +
        "  gl_FragColor = sharp;\n" +
        "}";
    private int amountHandle, texelSizeHandle;
    private float amount = 0.5f;

    public SharpenFilter() { super(FRAG); }

    @Override
    public void prepare(int w, int h) {
        super.prepare(w, h);
        amountHandle = GLES20.glGetUniformLocation(program, "uAmount");
        texelSizeHandle = GLES20.glGetUniformLocation(program, "uTexelSize");
        GLES20.glUseProgram(program);
        GLES20.glUniform2f(texelSizeHandle, 1f/w, 1f/h);
    }

    public void setAmount(float a) { amount = Math.max(0f, a); }

    @Override
    public void apply(int tex, boolean oes, float[] mvp) {
        GLES20.glUseProgram(program);
        GLES20.glUniform1f(amountHandle, amount);
        super.apply(tex, oes, mvp);
    }
}