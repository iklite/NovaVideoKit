package com.ikechi.studio.novavideo.filters;

import android.opengl.GLES20;

public class SepiaFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform float uIntensity;\n" +
        "void main() {\n" +
        "  vec4 c = texture2D(sTexture, vTextureCoord);\n" +
        "  vec3 sepia = vec3(1.2, 1.0, 0.8);\n" +
        "  gl_FragColor = vec4(mix(c.rgb, sepia, uIntensity), c.a);\n" +
        "}";
    private int intensityHandle;
    private float intensity = 0.7f;

    public SepiaFilter() { super(FRAG); }

    @Override
    public void prepare(int w, int h) {
        super.prepare(w, h);
        intensityHandle = GLES20.glGetUniformLocation(program, "uIntensity");
    }

    public void setIntensity(float v) { intensity = Math.max(0f, Math.min(1f, v)); }

    @Override
    public void apply(int tex, boolean oes, float[] mvp) {
        GLES20.glUseProgram(program);
        GLES20.glUniform1f(intensityHandle, intensity);
        super.apply(tex, oes, mvp);
    }
}