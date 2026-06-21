package com.ikechi.studio.novavideo.filters;

import android.opengl.GLES20;

public class CropFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform vec4 uCrop;\n" + // left, top, right, bottom in [0,1]
        "void main() {\n" +
        "  vec2 uv = vTextureCoord;\n" +
        "  float x = mix(uCrop.x, uCrop.z, uv.x);\n" +
        "  float y = mix(uCrop.y, uCrop.w, uv.y);\n" +
        "  if (x < 0.0 || x > 1.0 || y < 0.0 || y > 1.0) discard;\n" +
        "  gl_FragColor = texture2D(sTexture, vec2(x, y));\n" +
        "}";
    private int cropHandle;
    private float[] crop = {0f, 0f, 1f, 1f};

    public CropFilter() { super(FRAG); }

    @Override
    public void prepare(int w, int h) {
        super.prepare(w, h);
        cropHandle = GLES20.glGetUniformLocation(program, "uCrop");
    }

    public void setCropRect(float left, float top, float right, float bottom) {
        crop[0] = Math.max(0f, left);
        crop[1] = Math.max(0f, top);
        crop[2] = Math.min(1f, right);
        crop[3] = Math.min(1f, bottom);
    }

    @Override
    public void apply(int tex, boolean oes, float[] mvp) {
        GLES20.glUseProgram(program);
        GLES20.glUniform4f(cropHandle, crop[0], crop[1], crop[2], crop[3]);
        super.apply(tex, oes, mvp);
    }
}