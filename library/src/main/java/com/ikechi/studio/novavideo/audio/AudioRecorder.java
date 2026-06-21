package com.ikechi.studio.novavideo.audio;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

import com.ikechi.studio.IkLog;

import java.io.FileOutputStream;
import java.io.IOException;

public class AudioRecorder {
    private static final String TAG = "AudioRecorder";
    private static final int SAMPLE_RATE = 44100;
    private AudioRecord recorder;
    private Thread recordingThread;
    private String outputPath;
    private volatile boolean isRecording = false;

    public void start(String outputPath) {
        this.outputPath = outputPath;
        int minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        recorder = new AudioRecord(MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, minBuffer * 2);
        if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
            IkLog.e(TAG, "AudioRecord not initialized");
            return;
        }
        recorder.startRecording();
        isRecording = true;
        recordingThread = new Thread(() -> {
            try (FileOutputStream fos = new FileOutputStream(outputPath)) {
                byte[] buffer = new byte[minBuffer];
                while (isRecording) {
                    int read = recorder.read(buffer, 0, buffer.length);
                    if (read > 0) fos.write(buffer, 0, read);
                }
            } catch (IOException e) {
                IkLog.e(TAG, "Recording write error", e);
            }
        });
        recordingThread.start();
    }

    public void stop() {
        isRecording = false;
        if (recorder != null) {
            recorder.stop();
            recorder.release();
            recorder = null;
        }
        try { if (recordingThread != null) recordingThread.join(1000); } catch (InterruptedException ignored) {}
    }
}