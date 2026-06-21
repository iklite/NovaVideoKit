package com.ikechi.studio.novavideo.filters;

import android.opengl.GLES20;

public class SaturationFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform float uSaturation;\n" +
        "void main() {\n" +
        "  vec4 c = texture2D(sTexture, vTextureCoord);\n" +
        "  float lum = dot(c.rgb, vec3(0.2126, 0.7152, 0.0722));\n" +
        "  c.rgb = lum + uSaturation * (c.rgb - lum);\n" +
        "  gl_FragColor = c;\n" +
        "}";
    private int saturationHandle;
    private float saturation = 1f;

    public SaturationFilter() { super(FRAG); }

    @Override
    public void prepare(int w, int h) {
        super.prepare(w, h);
        saturationHandle = GLES20.glGetUniformLocation(program, "uSaturation");
    }

    public void setSaturation(float s) { saturation = s; }

    @Override
    public void apply(int tex, boolean oes, float[] mvp) {
        GLES20.glUseProgram(program);
        GLES20.glUniform1f(saturationHandle, saturation);
        super.apply(tex, oes, mvp);
    }
}