package com.ikechi.studio.novavideo.filters;

import android.opengl.GLES20;

public class BrightnessContrastFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform float uBrightness;\n" +
        "uniform float uContrast;\n" +
        "void main() {\n" +
        "  vec4 c = texture2D(sTexture, vTextureCoord);\n" +
        "  c.rgb = (c.rgb - 0.5) * uContrast + 0.5 + uBrightness;\n" +
        "  gl_FragColor = c;\n" +
        "}";
    private int brightnessHandle, contrastHandle;
    private float brightness = 0f, contrast = 1f;

    public BrightnessContrastFilter() { super(FRAG); }

    @Override
    public void prepare(int w, int h) {
        super.prepare(w, h);
        brightnessHandle = GLES20.glGetUniformLocation(program, "uBrightness");
        contrastHandle = GLES20.glGetUniformLocation(program, "uContrast");
    }

    public void setBrightness(float b) { brightness = b; }
    public void setContrast(float c) { contrast = c; }

    @Override
    public void apply(int tex, boolean oes, float[] mvp) {
        GLES20.glUseProgram(program);
        GLES20.glUniform1f(brightnessHandle, brightness);
        GLES20.glUniform1f(contrastHandle, contrast);
        super.apply(tex, oes, mvp);
    }
}