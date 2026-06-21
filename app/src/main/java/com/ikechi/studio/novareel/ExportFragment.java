package com.ikechi.studio.novareel;

import android.os.Bundle;
import android.os.Environment;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.ikechi.studio.novavideo.NovaEngine;
import com.ikechi.studio.novavideo.export.VideoExporter;
import com.ikechi.studio.IkLog;

public class ExportFragment extends Fragment {
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_export, container, false);
        Button btnExport = v.findViewById(R.id.btn_export);
        ProgressBar progress = v.findViewById(R.id.progress);
        TextView status = v.findViewById(R.id.status);

        btnExport.setOnClickListener(view -> {
            String out = Environment.getExternalStorageDirectory().getAbsolutePath() + "/nova_reel_export.mp4";
            progress.setVisibility(View.VISIBLE);
            status.setText(R.string.exporting);
            NovaEngine.getInstance().getEngine().exportToFile(out, new VideoExporter.ExportCallback() {
                @Override public void onProgress(int percent) { progress.setProgress(percent); }
                @Override public void onComplete(String path) {
                    progress.setVisibility(View.GONE);
                    status.setText(getString(R.string.done) + ": " + path);
                }
                @Override public void onError(Exception e) {
                    progress.setVisibility(View.GONE);
                    status.setText(getString(R.string.error) + ": " + e.getMessage());
                    IkLog.e("Export", "Failed", e);
                }
            });
        });
        return v;
    }
}