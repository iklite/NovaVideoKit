package com.ikechi.studio.novavideo.filters;

import android.graphics.Bitmap;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLUtils;

import com.ikechi.studio.novavideo.utils.ShaderUtils;

public class OverlayBlendFilter extends BaseVideoFilter {

    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform sampler2D sOverlay;\n" +
        "uniform float uOpacity;\n" +
        "void main() {\n" +
        "  vec4 base = texture2D(sTexture, vTextureCoord);\n" +
        "  vec4 overlay = texture2D(sOverlay, vTextureCoord);\n" +
        "  gl_FragColor = mix(base, overlay, overlay.a * uOpacity);\n" +
        "}";

    private int overlayTexHandle, opacityHandle;
    private int overlayTexId = -1;
    private Bitmap overlayBitmap;
    private float opacity = 1f;

    public OverlayBlendFilter() {
        super(FRAG);
    }

    @Override
    public void prepare(int w, int h) {
        super.prepare(w, h);
        overlayTexHandle = GLES20.glGetUniformLocation(program, "sOverlay");
        opacityHandle = GLES20.glGetUniformLocation(program, "uOpacity");
    }

    public void setOverlayBitmap(Bitmap bmp) {
        overlayBitmap = bmp;
        if (overlayTexId == -1) {
            int[] tex = new int[1];
            GLES20.glGenTextures(1, tex, 0);
            overlayTexId = tex[0];
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTexId);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
    }

    public void setOpacity(float o) {
        opacity = Math.max(0f, Math.min(1f, o));
    }

    @Override
    public void apply(int tex, boolean oes, float[] mvp) {
        if (overlayTexId == -1) {
            // No overlay image set – pass through
            super.apply(tex, oes, mvp);
            return;
        }

        GLES20.glUseProgram(program);
        GLES20.glUniformMatrix4fv(mvpMatrixHandle, 1, false, mvp, 0);

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        int target = oes ? GLES11Ext.GL_TEXTURE_EXTERNAL_OES : GLES20.GL_TEXTURE_2D;
        GLES20.glBindTexture(target, tex);
        GLES20.glUniform1i(texSamplerHandle, 0);

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTexId);
        GLES20.glUniform1i(overlayTexHandle, 1);

        GLES20.glUniform1f(opacityHandle, opacity);

        ShaderUtils.drawQuad(program);
    }
}