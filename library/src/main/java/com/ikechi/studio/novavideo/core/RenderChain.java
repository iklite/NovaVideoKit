package com.ikechi.studio.novavideo.core;

import com.ikechi.studio.novavideo.filters.BaseVideoFilter;
import com.ikechi.studio.novavideo.utils.ShaderUtils;

import java.util.ArrayList;
import java.util.List;

import static android.opengl.GLES20.*;

public class RenderChain {
    private final List<BaseVideoFilter> filters = new ArrayList<>();
    private int videoWidth, videoHeight;
    private int[] fboIds;
    private int[] fbTextures;
    private boolean prepared = false;

    public void prepare(int width, int height) {
        this.videoWidth = width;
        this.videoHeight = height;
        recreateFbos();
        prepared = true;
    }

    private void recreateFbos() {
        if (fboIds != null) {
            glDeleteFramebuffers(fboIds.length, fboIds, 0);
            glDeleteTextures(fbTextures.length, fbTextures, 0);
        }
        int n = filters.size();
        if (n == 0) return;
        fboIds = new int[n];
        fbTextures = new int[n];
        glGenFramebuffers(n, fboIds, 0);
        glGenTextures(n, fbTextures, 0);
        for (int i = 0; i < n; i++) {
            glBindTexture(GL_TEXTURE_2D, fbTextures[i]);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, videoWidth, videoHeight, 0, GL_RGBA, GL_UNSIGNED_BYTE, null);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glBindFramebuffer(GL_FRAMEBUFFER, fboIds[i]);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, fbTextures[i], 0);
        }
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    public void add(BaseVideoFilter filter) {
        filters.add(filter);
        filter.prepare(videoWidth, videoHeight);
        if (prepared) recreateFbos();
    }

    public void add(int index, BaseVideoFilter filter) {
        filters.add(index, filter);
        filter.prepare(videoWidth, videoHeight);
        if (prepared) recreateFbos();
    }

    public void remove(BaseVideoFilter filter) {
        filters.remove(filter);
        if (prepared) recreateFbos();
    }

    public void clear() {
        filters.clear();
        if (prepared) recreateFbos();
    }

    public List<BaseVideoFilter> getFilters() { return filters; }

    /**
     * Run the filter chain.
     * @param inputTex OES texture (video frame)
     * @param outputFbo 0 for screen, or offscreen target for export
     * @param mvpMatrix transformation matrix
     */
    public void render(int inputTex, int outputFbo, float[] mvpMatrix) {
        if (filters.isEmpty()) {
            glBindFramebuffer(GL_FRAMEBUFFER, outputFbo);
            glViewport(0, 0, videoWidth, videoHeight);
            ShaderUtils.renderOesTexture(inputTex, mvpMatrix);
            return;
        }

        int currentTex = inputTex;
        boolean currentIsOes = true;

        for (int i = 0; i < filters.size(); i++) {
            BaseVideoFilter f = filters.get(i);
            int targetFbo = (i == filters.size() - 1) ? outputFbo : fboIds[i];
            glBindFramebuffer(GL_FRAMEBUFFER, targetFbo);
            glViewport(0, 0, videoWidth, videoHeight);
            glClear(GL_COLOR_BUFFER_BIT);
            f.apply(currentTex, currentIsOes, mvpMatrix);
            // After apply, the output is in the attached texture of targetFbo.
            // For next filter, we use the texture attached to this FBO (if we created one).
            currentTex = (i < filters.size() - 1) ? fbTextures[i] : 0;
            currentIsOes = false;
        }
    }
}