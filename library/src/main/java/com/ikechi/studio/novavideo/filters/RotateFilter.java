package com.ikechi.studio.novavideo.filters;

import android.opengl.GLES20;

public class RotateFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform float uAngle;\n" + // 0, 90, 180, 270
        "void main() {\n" +
        "  vec2 uv = vTextureCoord;\n" +
        "  float rad = radians(uAngle);\n" +
        "  uv -= 0.5;\n" +
        "  float c = cos(rad), s = sin(rad);\n" +
        "  uv = vec2(uv.x * c - uv.y * s, uv.x * s + uv.y * c);\n" +
        "  uv += 0.5;\n" +
        "  if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) discard;\n" +
        "  gl_FragColor = texture2D(sTexture, uv);\n" +
        "}";
    private int angleHandle;
    private int angle = 0;

    public RotateFilter() { super(FRAG); }

    @Override
    public void prepare(int w, int h) {
        super.prepare(w, h);
        angleHandle = GLES20.glGetUniformLocation(program, "uAngle");
    }

    public void setAngle(int degrees) {
        angle = ((degrees % 360) + 360) % 360;
    }

    @Override
    public void apply(int tex, boolean oes, float[] mvp) {
        GLES20.glUseProgram(program);
        GLES20.glUniform1f(angleHandle, (float) angle);
        super.apply(tex, oes, mvp);
    }
}