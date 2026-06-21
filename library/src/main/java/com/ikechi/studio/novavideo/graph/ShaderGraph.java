package com.ikechi.studio.novavideo.graph;

import android.opengl.GLES20;

import com.ikechi.studio.IkLog;
import com.ikechi.studio.novavideo.core.RenderChain;
import com.ikechi.studio.novavideo.filters.*;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Iterator;

public class ShaderGraph {
    private static final String TAG = "ShaderGraph";

    public static void load(String json, RenderChain chain) {
        chain.clear();
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                String type = obj.getString("type");
                BaseVideoFilter filter = createFilter(type);
                if (filter == null) continue;

                JSONObject params = obj.optJSONObject("params");
                if (params != null) {
                    Iterator<String> it = params.keys();
                    while (it.hasNext()) {
                        String key = it.next();
                        try {
                            double value = params.getDouble(key);
                            // Dispatch to known parameter setters
                            switch (key) {
                                case "intensity": // Sepia
                                    if (filter instanceof SepiaFilter)
                                        ((SepiaFilter) filter).setIntensity((float) value);
                                    break;
                                case "brightness":
                                    if (filter instanceof BrightnessContrastFilter)
                                        ((BrightnessContrastFilter) filter).setBrightness((float) value);
                                    break;
                                case "contrast":
                                    if (filter instanceof BrightnessContrastFilter)
                                        ((BrightnessContrastFilter) filter).setContrast((float) value);
                                    break;
                                case "saturation":
                                    if (filter instanceof SaturationFilter)
                                        ((SaturationFilter) filter).setSaturation((float) value);
                                    break;
                                case "size":
                                    if (filter instanceof VignetteFilter)
                                        ((VignetteFilter) filter).setSize((float) value);
                                    break;
                                case "darkness":
                                    if (filter instanceof VignetteFilter)
                                        ((VignetteFilter) filter).setDarkness((float) value);
                                    break;
                                case "radius":
                                    if (filter instanceof GaussianBlurFilter)
                                        ((GaussianBlurFilter) filter).setRadius((float) value);
                                    break;
                                case "amount":
                                    if (filter instanceof SharpenFilter)
                                        ((SharpenFilter) filter).setAmount((float) value);
                                    break;
                                case "blockSize":
                                    if (filter instanceof PixelateFilter)
                                        ((PixelateFilter) filter).setBlockSize((float) value);
                                    break;
                                case "threshold":
                                    if (filter instanceof EdgeDetectionFilter)
                                        ((EdgeDetectionFilter) filter).setThreshold((float) value);
                                    break;
                                case "tolerance":
                                    if (filter instanceof ChromaKeyFilter)
                                        ((ChromaKeyFilter) filter).setTolerance((float) value);
                                    break;
                                case "horizontal":
                                    if (filter instanceof MirrorFilter)
                                        ((MirrorFilter) filter).setHorizontal(value != 0.0);
                                    break;
                                case "angle":
                                    if (filter instanceof RotateFilter)
                                        ((RotateFilter) filter).setAngle((int) value);
                                    break;
                                case "alpha":
                                    if (filter instanceof FadeFilter)
                                        ((FadeFilter) filter).setAlpha((float) value);
                                    break;
                                case "opacity":
                                    if (filter instanceof OverlayBlendFilter)
                                        ((OverlayBlendFilter) filter).setOpacity((float) value);
                                    break;
                                case "segments":
                                    if (filter instanceof KaleidoscopeFilter)
                                        ((KaleidoscopeFilter) filter).setSegments((int) value);
                                    break;
                                case "strength":
                                    if (filter instanceof GlitchFilter)
                                        ((GlitchFilter) filter).setStrength((float) value);
                                    break;
                                case "seed":
                                    if (filter instanceof GlitchFilter)
                                        ((GlitchFilter) filter).setSeed((float) value);
                                    break;
                                case "cropLeft":
                                    if (filter instanceof CropFilter && params.has("cropTop"))
                                        ((CropFilter) filter).setCropRect(
                                                (float) params.getDouble("cropLeft"),
                                                (float) params.getDouble("cropTop"),
                                                (float) params.getDouble("cropRight"),
                                                (float) params.getDouble("cropBottom"));
                                    break;
                                // Add more as needed
                            }
                        } catch (Exception ignored) {}
                    }
                }
                chain.add(filter);
            }
        } catch (Exception e) {
            IkLog.e(TAG, "load failed", e);
        }
    }

    public static String save(RenderChain chain) {
        JSONArray arr = new JSONArray();
        for (BaseVideoFilter f : chain.getFilters()) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("type", f.getClass().getSimpleName());
                // We could add params reflection here, but the current filters don't have getters.
                // For now, we store only the type.
                arr.put(obj);
            } catch (Exception ignored) {}
        }
        return arr.toString();
    }

    private static BaseVideoFilter createFilter(String className) {
        switch (className) {
            case "GrayscaleFilter": return new GrayscaleFilter();
            case "SepiaFilter": return new SepiaFilter();
            case "InvertFilter": return new InvertFilter();
            case "BrightnessContrastFilter": return new BrightnessContrastFilter();
            case "SaturationFilter": return new SaturationFilter();
            case "VignetteFilter": return new VignetteFilter();
            case "GaussianBlurFilter": return new GaussianBlurFilter();
            case "SharpenFilter": return new SharpenFilter();
            case "PixelateFilter": return new PixelateFilter();
            case "EdgeDetectionFilter": return new EdgeDetectionFilter();
            case "ChromaKeyFilter": return new ChromaKeyFilter();
            case "MirrorFilter": return new MirrorFilter();
            case "FlipFilter": return new FlipFilter();
            case "RotateFilter": return new RotateFilter();
            case "CropFilter": return new CropFilter();
            case "FadeFilter": return new FadeFilter();
            case "OverlayBlendFilter": return new OverlayBlendFilter();
            case "ColorMatrixFilter": return new ColorMatrixFilter();
            case "KaleidoscopeFilter": return new KaleidoscopeFilter();
            case "GlitchFilter": return new GlitchFilter();
        }
        return null;
    }
}