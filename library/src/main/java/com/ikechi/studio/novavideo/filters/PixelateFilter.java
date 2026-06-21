package com.ikechi.studio.novavideo.filters;

import android.opengl.GLES20;

public class PixelateFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform float uBlockSize;\n" +
        "uniform vec2 uTexelSize;\n" +
        "void main() {\n" +
        "  float pixelSize = uBlockSize * 0.01;\n" +
        "  vec2 coord = floor(vTextureCoord / pixelSize) * pixelSize;\n" +
        "  gl_FragColor = texture2D(sTexture, coord);\n" +
        "}";
    private int blockSizeHandle;
    private float blockSize = 0.05f;

    public PixelateFilter() { super(FRAG); }

    @Override
    public void prepare(int w, int h) {
        super.prepare(w, h);
        blockSizeHandle = GLES20.glGetUniformLocation(program, "uBlockSize");
    }

    public void setBlockSize(float s) { blockSize = Math.max(0.01f, s); }

    @Override
    public void apply(int tex, boolean oes, float[] mvp) {
        GLES20.glUseProgram(program);
        GLES20.glUniform1f(blockSizeHandle, blockSize);
        super.apply(tex, oes, mvp);
    }
}