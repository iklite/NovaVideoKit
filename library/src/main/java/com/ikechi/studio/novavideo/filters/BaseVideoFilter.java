package com.ikechi.studio.novavideo.filters;

import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.Matrix;

import com.ikechi.studio.novavideo.utils.ShaderUtils;

public abstract class BaseVideoFilter {
    protected int program;
    protected int mvpMatrixHandle;
    protected int texSamplerHandle;
    protected int videoWidth, videoHeight;

    private static final String VERTEX_SHADER =
        "uniform mat4 uMVPMatrix;\n" +
        "attribute vec4 aPosition;\n" +
        "attribute vec4 aTextureCoord;\n" +
        "varying vec2 vTextureCoord;\n" +
        "void main() {\n" +
        "  gl_Position = uMVPMatrix * aPosition;\n" +
        "  vTextureCoord = aTextureCoord.xy;\n" +
        "}";

    private final String fragmentSource;

    public BaseVideoFilter(String fragmentShader) {
        this.fragmentSource = fragmentShader;
    }

    public void prepare(int width, int height) {
        this.videoWidth = width;
        this.videoHeight = height;
        program = ShaderUtils.createProgram(VERTEX_SHADER, fragmentSource);
        mvpMatrixHandle = GLES20.glGetUniformLocation(program, "uMVPMatrix");
        texSamplerHandle = GLES20.glGetUniformLocation(program, "sTexture");
    }

    public void apply(int inputTex, boolean isOes, float[] mvpMatrix) {
        GLES20.glUseProgram(program);
        GLES20.glUniformMatrix4fv(mvpMatrixHandle, 1, false, mvpMatrix, 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        int target = isOes ? GLES11Ext.GL_TEXTURE_EXTERNAL_OES : GLES20.GL_TEXTURE_2D;
        GLES20.glBindTexture(target, inputTex);
        GLES20.glUniform1i(texSamplerHandle, 0);
        ShaderUtils.drawQuad(program);
    }

    public void release() {
        if (program != 0) GLES20.glDeleteProgram(program);
    }
}