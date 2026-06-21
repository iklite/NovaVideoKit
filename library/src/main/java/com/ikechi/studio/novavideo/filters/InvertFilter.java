package com.ikechi.studio.novavideo.filters;

public class InvertFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "void main() {\n" +
        "  vec4 c = texture2D(sTexture, vTextureCoord);\n" +
        "  gl_FragColor = vec4(1.0 - c.rgb, c.a);\n" +
        "}";
    public InvertFilter() { super(FRAG); }
}