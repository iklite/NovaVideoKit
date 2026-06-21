package com.ikechi.studio.novavideo.filters;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLUtils;

import com.ikechi.studio.IkLog;
import com.ikechi.studio.novavideo.core.VideoPlayerEngine;
import com.ikechi.studio.novavideo.subtitle.SubtitleParser;
import com.ikechi.studio.novavideo.utils.ShaderUtils;

public class SubtitleOverlayFilter extends BaseVideoFilter {

    private static final String FRAG_OVERLAY =
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform sampler2D sTexture;\n" +
        "uniform sampler2D sOverlay;\n" +
        "void main() {\n" +
        "  vec4 video = texture2D(sTexture, vTextureCoord);\n" +
        "  vec4 overlay = texture2D(sOverlay, vTextureCoord);\n" +
        "  gl_FragColor = mix(video, overlay, overlay.a);\n" +
        "}";

    private SubtitleParser parser;
    private VideoPlayerEngine engine;
    private boolean enabled = true;

    private Bitmap subtitleBitmap;
    private int overlayTexId = -1;
    private Paint paint;
    private int canvasW, canvasH;

    public SubtitleOverlayFilter(SubtitleParser parser, VideoPlayerEngine engine) {
        super(FRAG_OVERLAY);
        this.parser = parser;
        this.engine = engine;
        paint = new Paint();
        paint.setColor(Color.WHITE);
        paint.setTextSize(48);
        paint.setAntiAlias(true);
    }

    public void setSubtitleParser(SubtitleParser parser) {
        this.parser = parser;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    public void prepare(int w, int h) {
        super.prepare(w, h);
        canvasW = w;
        canvasH = h;
    }

    @Override
    public void apply(int inputTex, boolean isOes, float[] mvpMatrix) {
        // If subtitles are disabled or no parser/engine, just draw the video normally
        if (!enabled || parser == null || engine == null) {
            super.apply(inputTex, isOes, mvpMatrix);
            return;
        }

        // Get the current playback position
        long positionMs = engine.getCurrentPositionUs() / 1000;
        String text = parser.getSubtitle(positionMs);

        // No subtitle for this moment → draw video only
        if (text == null || text.isEmpty()) {
            super.apply(inputTex, isOes, mvpMatrix);
            return;
        }

        // ── Render subtitle text into the overlay bitmap ──
        if (subtitleBitmap == null || subtitleBitmap.getWidth() != canvasW || subtitleBitmap.getHeight() != canvasH) {
            subtitleBitmap = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888);
        }
        subtitleBitmap.eraseColor(Color.TRANSPARENT);
        Canvas canvas = new Canvas(subtitleBitmap);
        canvas.drawText(text, 50, canvasH - 80, paint);

        // Upload the overlay bitmap to a GL texture (lazy creation)
        if (overlayTexId == -1) {
            int[] texArr = new int[1];
            GLES20.glGenTextures(1, texArr, 0);
            overlayTexId = texArr[0];
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTexId);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, subtitleBitmap, 0);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);

        // ── Draw with our two‑texture shader ──
        GLES20.glUseProgram(program);

        // Set the MVP matrix
        GLES20.glUniformMatrix4fv(mvpMatrixHandle, 1, false, mvpMatrix, 0);

        // Bind the video texture to unit 0
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        int target = isOes ? GLES11Ext.GL_TEXTURE_EXTERNAL_OES : GLES20.GL_TEXTURE_2D;
        GLES20.glBindTexture(target, inputTex);
        GLES20.glUniform1i(texSamplerHandle, 0);

        // Bind the overlay texture to unit 1
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTexId);
        int overlayHandle = GLES20.glGetUniformLocation(program, "sOverlay");
        GLES20.glUniform1i(overlayHandle, 1);

        // Draw the full‑screen quad
        ShaderUtils.drawQuad(program);
    }

    @Override
    public void release() {
        super.release();
        if (overlayTexId != -1) {
            int[] t = {overlayTexId};
            GLES20.glDeleteTextures(1, t, 0);
            overlayTexId = -1;
        }
        if (subtitleBitmap != null && !subtitleBitmap.isRecycled()) {
            subtitleBitmap.recycle();
        }
    }
}