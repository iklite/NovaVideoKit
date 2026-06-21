package com.ikechi.studio.novavideo.filters;

public class FlipFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "void main() {\n" +
        "  vec2 uv = vec2(vTextureCoord.x, 1.0 - vTextureCoord.y);\n" +
        "  gl_FragColor = texture2D(sTexture, uv);\n" +
        "}";
    public FlipFilter() { super(FRAG); }
}