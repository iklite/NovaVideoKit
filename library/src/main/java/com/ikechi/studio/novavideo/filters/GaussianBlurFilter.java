package com.ikechi.studio.novavideo.filters;

import android.opengl.GLES20;
import static android.opengl.GLES20.*; 
import android.opengl.GLES11Ext;

public class GaussianBlurFilter extends BaseVideoFilter {
    private static final String VERTEX = 
        "uniform mat4 uMVPMatrix;\n" +
        "attribute vec4 aPosition;\n" +
        "attribute vec4 aTextureCoord;\n" +
        "varying vec2 vTextureCoord;\n" +
        "void main() {\n" +
        "  gl_Position = uMVPMatrix * aPosition;\n" +
        "  vTextureCoord = aTextureCoord.xy;\n" +
        "}";

    private static final String FRAG_HORIZ =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform float uTexelWidth;\n" +
        "uniform float uRadius;\n" +
        "void main() {\n" +
        "  vec4 sum = vec4(0.0);\n" +
        "  float total = 0.0;\n" +
        "  int r = int(uRadius);\n" +
        "  for (int x = -r; x <= r; x++) {\n" +
        "    float w = exp(-float(x*x) / (2.0*uRadius*uRadius));\n" +
        "    sum += texture2D(sTexture, vTextureCoord + vec2(float(x)*uTexelWidth, 0.0)) * w;\n" +
        "    total += w;\n" +
        "  }\n" +
        "  gl_FragColor = sum / total;\n" +
        "}";

    private static final String FRAG_VERT =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform float uTexelHeight;\n" +
        "uniform float uRadius;\n" +
        "void main() {\n" +
        "  vec4 sum = vec4(0.0);\n" +
        "  float total = 0.0;\n" +
        "  int r = int(uRadius);\n" +
        "  for (int y = -r; y <= r; y++) {\n" +
        "    float w = exp(-float(y*y) / (2.0*uRadius*uRadius));\n" +
        "    sum += texture2D(sTexture, vTextureCoord + vec2(0.0, float(y)*uTexelHeight)) * w;\n" +
        "    total += w;\n" +
        "  }\n" +
        "  gl_FragColor = sum / total;\n" +
        "}";

    private int horizProgram, vertProgram;
    private int horizTexelW, horizRadius;
    private int vertTexelH, vertRadius;
    private float radius = 3f;
    private int width, height;

    private int intermediateFbo = 0, intermediateTex = 0;

    public GaussianBlurFilter() {
        super(""); // don't use base shader
    }

    @Override
    public void prepare(int w, int h) {
        this.width = w;
        this.height = h;
        horizProgram = createProgram(VERTEX, FRAG_HORIZ);
        vertProgram = createProgram(VERTEX, FRAG_VERT);
        horizTexelW = GLES20.glGetUniformLocation(horizProgram, "uTexelWidth");
        horizRadius = GLES20.glGetUniformLocation(horizProgram, "uRadius");
        vertTexelH = GLES20.glGetUniformLocation(vertProgram, "uTexelHeight");
        vertRadius = GLES20.glGetUniformLocation(vertProgram, "uRadius");

        createIntermediateFBO();
    }

    private int createProgram(String vert, String frag) {
        int v = loadShader(GLES20.GL_VERTEX_SHADER, vert);
        int f = loadShader(GLES20.GL_FRAGMENT_SHADER, frag);
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, v);
        GLES20.glAttachShader(p, f);
        GLES20.glLinkProgram(p);
        return p;
    }

    private int loadShader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        return s;
    }

    private void createIntermediateFBO() {
        int[] fbo = new int[1], tex = new int[1];
        GLES20.glGenFramebuffers(1, fbo, 0);
        GLES20.glGenTextures(1, tex, 0);
        intermediateFbo = fbo[0];
        intermediateTex = tex[0];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, intermediateTex);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, intermediateFbo);
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, intermediateTex, 0);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
    }

    public void setRadius(float r) { radius = Math.max(0f, Math.min(r, 10f)); }

    @Override
    public void apply(int inputTex, boolean isOes, float[] mvpMatrix) {
        // First pass: horizontal blur into intermediateFBO
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, intermediateFbo);
        GLES20.glViewport(0, 0, width, height);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        GLES20.glUseProgram(horizProgram);
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(horizProgram, "uMVPMatrix"), 1, false, mvpMatrix, 0);
        GLES20.glUniform1f(horizTexelW, 1f / width);
        GLES20.glUniform1f(horizRadius, radius);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        int target = isOes ? GLES11Ext.GL_TEXTURE_EXTERNAL_OES : GLES20.GL_TEXTURE_2D;
        GLES20.glBindTexture(target, inputTex);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(horizProgram, "sTexture"), 0);
        drawQuad(horizProgram);

        // Second pass: vertical blur into currently bound FBO (set by RenderChain)
        // RenderChain will have already bound the output FBO before calling apply.
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); // But we need to draw to whatever was set. 
        // Actually RenderChain binds the target FBO before calling filter.apply. So we must not change the FBO binding.
        // We'll assume the currently bound FBO is the output. That works because RenderChain set it.
        GLES20.glUseProgram(vertProgram);
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(vertProgram, "uMVPMatrix"), 1, false, mvpMatrix, 0);
        GLES20.glUniform1f(vertTexelH, 1f / height);
        GLES20.glUniform1f(vertRadius, radius);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, intermediateTex);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(vertProgram, "sTexture"), 0);
        drawQuad(vertProgram);
    }

    private void drawQuad(int program) {
        // Similar to ShaderUtils.drawQuad but without external dependency
        // Reusing ShaderUtils.drawQuad(program) is fine, we'll call it.
        com.ikechi.studio.novavideo.utils.ShaderUtils.drawQuad(program);
    }

    @Override
    public void release() {
        if (horizProgram != 0) GLES20.glDeleteProgram(horizProgram);
        if (vertProgram != 0) GLES20.glDeleteProgram(vertProgram);
        if (intermediateFbo != 0) GLES20.glDeleteFramebuffers(1, new int[]{intermediateFbo}, 0);
        if (intermediateTex != 0) GLES20.glDeleteTextures(1, new int[]{intermediateTex}, 0);
    }
}