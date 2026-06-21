package com.ikechi.studio.novavideo.filters;

import android.opengl.GLES20;

public class KaleidoscopeFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform int uSegments;\n" +
        "void main() {\n" +
        "  vec2 uv = vTextureCoord - 0.5;\n" +
        "  float angle = atan(uv.y, uv.x);\n" +
        "  float segment = radians(360.0 / float(uSegments));\n" +
        "  angle = mod(angle, segment) - segment * 0.5;\n" +
        "  float r = length(uv);\n" +
        "  uv = vec2(cos(angle), sin(angle)) * r + 0.5;\n" +
        "  gl_FragColor = texture2D(sTexture, uv);\n" +
        "}";
    private int segmentsHandle;
    private int segments = 4;

    public KaleidoscopeFilter() { super(FRAG); }

    @Override
    public void prepare(int w, int h) {
        super.prepare(w, h);
        segmentsHandle = GLES20.glGetUniformLocation(program, "uSegments");
    }

    public void setSegments(int s) { segments = Math.max(2, Math.min(16, s)); }

    @Override
    public void apply(int tex, boolean oes, float[] mvp) {
        GLES20.glUseProgram(program);
        GLES20.glUniform1i(segmentsHandle, segments);
        super.apply(tex, oes, mvp);
    }
}