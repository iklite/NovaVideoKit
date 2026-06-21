package com.ikechi.studio.novavideo.filters;

public class GrayscaleFilter extends BaseVideoFilter {
    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "void main() {\n" +
        "  vec4 c = texture2D(sTexture, vTextureCoord);\n" +
        "  float g = dot(c.rgb, vec3(0.299, 0.587, 0.114));\n" +
        "  gl_FragColor = vec4(vec3(g), c.a);\n" +
        "}";
    public GrayscaleFilter() { super(FRAG); }
}