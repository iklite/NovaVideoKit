package com.ikechi.studio.novavideo.filters;

import android.opengl.GLES20;

public class ColorMatrixFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform mat4 uColorMatrix;\n" +
        "void main() {\n" +
        "  vec4 c = texture2D(sTexture, vTextureCoord);\n" +
        "  gl_FragColor = uColorMatrix * c;\n" +
        "}";
    private int matrixHandle;
    private float[] matrix = {
        1,0,0,0,
        0,1,0,0,
        0,0,1,0,
        0,0,0,1
    };

    public ColorMatrixFilter() { super(FRAG); }

    @Override
    public void prepare(int w, int h) {
        super.prepare(w, h);
        matrixHandle = GLES20.glGetUniformLocation(program, "uColorMatrix");
    }

    public void setMatrix(float[] mat) {
        if (mat.length == 16) System.arraycopy(mat, 0, matrix, 0, 16);
    }

    @Override
    public void apply(int tex, boolean oes, float[] mvp) {
        GLES20.glUseProgram(program);
        GLES20.glUniformMatrix4fv(matrixHandle, 1, false, matrix, 0);
        super.apply(tex, oes, mvp);
    }
}