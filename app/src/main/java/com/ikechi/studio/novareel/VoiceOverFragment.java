package com.ikechi.studio.novareel;

import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.ikechi.studio.IkLog;
import com.ikechi.studio.novareel.audio.SimpleFFT;

import java.util.ArrayList;
import java.util.List;

public class VoiceOverFragment extends Fragment {
    private static final String TAG = "VoiceOverFragment";
    private static final int SAMPLE_RATE = 44100;
    private static final int FFT_SIZE = 1024;
    private static final int DISPLAY_BINS = 64;

    private Button btnRecord, btnChartType;
    private LineChart lineChart;
    private BarChart barChart;

    private android.media.AudioRecord recorder;
    private HandlerThread recordThread;
    private Handler recordHandler;
    private volatile boolean isRecording = false;

    private SimpleFFT fft;
    private float[] fftInput;
    private float[] fftOutput;
    private float[] magnitudes;

    private LineDataSet lineDataSet;
    private BarDataSet barDataSet;
    private boolean showingBar = true;

    private Handler mainHandler = new Handler(Looper.getMainLooper());

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_voice_over, container, false);

        lineChart = v.findViewById(R.id.line_chart);
        barChart = v.findViewById(R.id.bar_chart);
        btnRecord = v.findViewById(R.id.btn_record);
        btnChartType = v.findViewById(R.id.btn_chart_type);

        fft = new SimpleFFT(FFT_SIZE);
        fftInput = new float[FFT_SIZE * 2];
        fftOutput = new float[FFT_SIZE * 2];
        magnitudes = new float[FFT_SIZE / 2];

        setupCharts();

        btnRecord.setOnClickListener(view -> {
            if (!isRecording) {
                startRecording();
                btnRecord.setText("Stop Recording");
            } else {
                stopRecording();
                btnRecord.setText("Start Recording");
            }
        });

        btnChartType.setOnClickListener(view -> toggleChartType());

        return v;
    }

    private void setupCharts() {
        lineDataSet = new LineDataSet(new ArrayList<>(), "Spectrum");
        lineDataSet.setColor(Color.CYAN);
        lineDataSet.setDrawCircles(false);
        lineDataSet.setDrawValues(false);
        LineData lineData = new LineData(lineDataSet);
        lineChart.setData(lineData);
        lineChart.getXAxis().setEnabled(false);
        lineChart.getAxisLeft().setAxisMinimum(0);
        lineChart.getAxisRight().setEnabled(false);
        lineChart.getDescription().setEnabled(false);
        lineChart.setDrawGridBackground(false);

        barDataSet = new BarDataSet(new ArrayList<>(), "Spectrum");
        barDataSet.setColor(Color.CYAN);
        barDataSet.setDrawValues(false);
        BarData barData = new BarData(barDataSet);
        barChart.setData(barData);
        barChart.getXAxis().setEnabled(false);
        barChart.getAxisLeft().setAxisMinimum(0);
        barChart.getAxisRight().setEnabled(false);
        barChart.getDescription().setEnabled(false);
        barChart.setDrawGridBackground(false);
    }

    private void toggleChartType() {
        if (showingBar) {
            barChart.setVisibility(View.GONE);
            lineChart.setVisibility(View.VISIBLE);
            btnChartType.setText("Line / Bar");
            showingBar = false;
        } else {
            lineChart.setVisibility(View.GONE);
            barChart.setVisibility(View.VISIBLE);
            btnChartType.setText("Bar / Line");
            showingBar = true;
        }
    }

    private void startRecording() {
        recordThread = new HandlerThread("AudioRecorder");
        recordThread.start();
        recordHandler = new Handler(recordThread.getLooper());

        int minBuf = android.media.AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                android.media.AudioFormat.CHANNEL_IN_MONO,
                android.media.AudioFormat.ENCODING_PCM_16BIT);

        recorder = new android.media.AudioRecord(
                android.media.MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                android.media.AudioFormat.CHANNEL_IN_MONO,
                android.media.AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2);

        if (recorder.getState() != android.media.AudioRecord.STATE_INITIALIZED) {
            IkLog.e(TAG, "AudioRecord failed to initialize");
            return;
        }
        recorder.startRecording();
        isRecording = true;

        recordHandler.post(new Runnable() {
            @Override
            public void run() {
                short[] buffer = new short[FFT_SIZE];
                while (isRecording) {
                    int read = recorder.read(buffer, 0, FFT_SIZE);
                    if (read > 0) {
                        for (int i = 0; i < FFT_SIZE; i++) {
                            fftInput[2 * i] = buffer[i] / 32768f;
                            fftInput[2 * i + 1] = 0f;
                        }
                        System.arraycopy(fftInput, 0, fftOutput, 0, fftInput.length);
                        fft.fft(fftOutput);
                        fft.magnitude(fftOutput, magnitudes);

                        float[] displayMag = new float[DISPLAY_BINS];
                        int step = (FFT_SIZE / 2) / DISPLAY_BINS;
                        for (int b = 0; b < DISPLAY_BINS; b++) {
                            float sum = 0;
                            for (int s = 0; s < step; s++) {
                                int idx = b * step + s;
                                if (idx < magnitudes.length) sum += magnitudes[idx];
                            }
                            displayMag[b] = sum / step;
                        }

                        mainHandler.post(() -> updateChart(displayMag));
                    }
                }
                recorder.stop();
                recorder.release();
                recorder = null;
            }
        });
    }

    private void stopRecording() {
        isRecording = false;
        recordThread.quitSafely();
    }

    private void updateChart(float[] spectrum) {
        List<Entry> lineEntries = new ArrayList<>();
        List<BarEntry> barEntries = new ArrayList<>();
        for (int i = 0; i < spectrum.length; i++) {
            lineEntries.add(new Entry(i, spectrum[i]));
            barEntries.add(new BarEntry(i, spectrum[i]));
        }

        lineDataSet.setValues(lineEntries);
        lineDataSet.notifyDataSetChanged();
        lineChart.notifyDataSetChanged();
        lineChart.invalidate();

        barDataSet.setValues(barEntries);
        barDataSet.notifyDataSetChanged();
        barChart.notifyDataSetChanged();
        barChart.invalidate();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (isRecording) stopRecording();
    }
}