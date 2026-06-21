package com.ikechi.studio.novareel;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.ikechi.studio.novavideo.NovaEngine;
import com.ikechi.studio.novavideo.filters.*;

import java.util.LinkedHashMap;
import java.util.Map;

public class FilterGalleryFragment extends Fragment {
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_filter_gallery, container, false);
        LinearLayout list = v.findViewById(R.id.filter_list);

        Map<String, BaseVideoFilter> filterMap = new LinkedHashMap<>();
        filterMap.put("Grayscale", new GrayscaleFilter());
        filterMap.put("Sepia", new SepiaFilter());
        filterMap.put("Invert", new InvertFilter());
        filterMap.put("Brightness/Contrast", new BrightnessContrastFilter());
        filterMap.put("Saturation", new SaturationFilter());
        filterMap.put("Vignette", new VignetteFilter());
        filterMap.put("Blur", new GaussianBlurFilter());
        filterMap.put("Sharpen", new SharpenFilter());
        filterMap.put("Pixelate", new PixelateFilter());
        filterMap.put("Edge Detection", new EdgeDetectionFilter());
        filterMap.put("Chroma Key", new ChromaKeyFilter());
        filterMap.put("Mirror", new MirrorFilter());
        filterMap.put("Flip", new FlipFilter());
        filterMap.put("Rotate", new RotateFilter());
        filterMap.put("Crop", new CropFilter());
        filterMap.put("Fade", new FadeFilter());
        filterMap.put("Overlay Blend", new OverlayBlendFilter());
        filterMap.put("Color Matrix", new ColorMatrixFilter());
        filterMap.put("Kaleidoscope", new KaleidoscopeFilter());
        filterMap.put("Glitch", new GlitchFilter());

        for (Map.Entry<String, BaseVideoFilter> entry : filterMap.entrySet()) {
            View row = inflater.inflate(R.layout.item_filter_switch, list, false);
            TextView name = row.findViewById(R.id.filter_name);
            Switch sw = row.findViewById(R.id.filter_switch);
            name.setText(entry.getKey());
            sw.setOnCheckedChangeListener((btn, checked) -> {
                if (checked) NovaEngine.getInstance().getEngine().addFilter(entry.getValue());
                else NovaEngine.getInstance().getEngine().removeFilter(entry.getValue());
            });
            list.addView(row);
        }
        return v;
    }
}