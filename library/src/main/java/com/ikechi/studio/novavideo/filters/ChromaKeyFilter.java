package com.ikechi.studio.novavideo.filters;

import android.opengl.GLES20;

public class ChromaKeyFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform vec3 uKeyColor;\n" +
        "uniform float uTolerance;\n" +
        "void main() {\n" +
        "  vec4 c = texture2D(sTexture, vTextureCoord);\n" +
        "  float diff = length(c.rgb - uKeyColor);\n" +
        "  if (diff < uTolerance) discard;\n" +
        "  gl_FragColor = c;\n" +
        "}";
    private int keyColorHandle, toleranceHandle;
    private float[] keyColor = {0f, 1f, 0f}; // green
    private float tolerance = 0.3f;

    public ChromaKeyFilter() { super(FRAG); }

    @Override
    public void prepare(int w, int h) {
        super.prepare(w, h);
        keyColorHandle = GLES20.glGetUniformLocation(program, "uKeyColor");
        toleranceHandle = GLES20.glGetUniformLocation(program, "uTolerance");
    }

    public void setKeyColor(float r, float g, float b) {
        keyColor[0] = r; keyColor[1] = g; keyColor[2] = b;
    }
    public void setTolerance(float t) { tolerance = t; }

    @Override
    public void apply(int tex, boolean oes, float[] mvp) {
        GLES20.glUseProgram(program);
        GLES20.glUniform3f(keyColorHandle, keyColor[0], keyColor[1], keyColor[2]);
        GLES20.glUniform1f(toleranceHandle, tolerance);
        super.apply(tex, oes, mvp);
    }
}