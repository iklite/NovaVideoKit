package com.ikechi.studio.novavideo.filters;

import android.opengl.GLES20;

public class MirrorFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform float uHorizontal;\n" +
        "void main() {\n" +
        "  vec2 uv = vTextureCoord;\n" +
        "  if (uHorizontal > 0.5) uv.x = 1.0 - uv.x;\n" +
        "  else uv.y = 1.0 - uv.y;\n" +
        "  gl_FragColor = texture2D(sTexture, uv);\n" +
        "}";
    private int horizHandle;
    private boolean horizontal = true;

    public MirrorFilter() { super(FRAG); }

    @Override
    public void prepare(int w, int h) {
        super.prepare(w, h);
        horizHandle = GLES20.glGetUniformLocation(program, "uHorizontal");
    }

    public void setHorizontal(boolean h) { horizontal = h; }

    @Override
    public void apply(int tex, boolean oes, float[] mvp) {
        GLES20.glUseProgram(program);
        GLES20.glUniform1f(horizHandle, horizontal ? 1f : 0f);
        super.apply(tex, oes, mvp);
    }
}