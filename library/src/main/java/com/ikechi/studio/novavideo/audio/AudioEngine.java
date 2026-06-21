package com.ikechi.studio.novavideo.audio;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;

import com.ikechi.studio.IkLog;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.List;

public class AudioEngine {
    private static final String TAG = "AudioEngine";
    private static final int SAMPLE_RATE = 44100;
    private static final int CHANNEL_CONFIG = AudioFormat.CHANNEL_OUT_STEREO;
    private static final int AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT;
    private static final int MAX_BUFFER_CACHE_SAMPLES = 44100 * 2;

    private final Context context;
    private final Uri sourceUri;
    private MediaExtractor audioExtractor;
    private MediaCodec audioDecoder;
    private int audioTrackIndex = -1;

    private AudioTrack audioTrack;
    private Thread playbackThread;
    private volatile boolean isPlaying = false;
    private volatile boolean released = false;
    private float volume = 1f;
    private boolean hasAudio = false;
    private boolean prepared = false;

    private final List<VoiceOver> voiceOvers = new ArrayList<>();
    private AudioRecorder recorder = null;
    private Runnable audioReadyListener;

    public AudioEngine(Context context, Uri sourceUri) {
        this.context = context;
        this.sourceUri = sourceUri;
        IkLog.d(TAG, "AudioEngine created");
    }

    public void setAudioReadyListener(Runnable listener) {
        this.audioReadyListener = listener;
    }

    private void notifyReady() {
        prepared = true;
        IkLog.d(TAG, "Audio engine ready (hasAudio=" + hasAudio + ")");
        if (audioReadyListener != null) {
            audioReadyListener.run();
        }
    }

    public void prepare() {
        IkLog.d(TAG, "prepare() called");
        if (released) {
            IkLog.w(TAG, "Already released");
            return;
        }
        if (prepared) {
            IkLog.d(TAG, "Audio engine already prepared");
            if (audioReadyListener != null) audioReadyListener.run();
            return;
        }

        try {
            audioExtractor = new MediaExtractor();
            audioExtractor.setDataSource(context, sourceUri, null);
            audioTrackIndex = -1;
            for (int i = 0; i < audioExtractor.getTrackCount(); i++) {
                MediaFormat fmt = audioExtractor.getTrackFormat(i);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    audioTrackIndex = i;
                    break;
                }
            }

            if (audioTrackIndex < 0) {
                IkLog.w(TAG, "No audio track in video");
                hasAudio = false;
                notifyReady();
                return;
            }

            hasAudio = true;
            audioExtractor.selectTrack(audioTrackIndex);
            MediaFormat fmt = audioExtractor.getTrackFormat(audioTrackIndex);
            String mime = fmt.getString(MediaFormat.KEY_MIME);
            IkLog.d(TAG, "Audio track found: " + mime);

            audioDecoder = MediaCodec.createDecoderByType(mime);
            audioDecoder.configure(fmt, null, null, 0);
            audioDecoder.start();

            int minBuf = AudioTrack.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT);
            audioTrack = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AUDIO_FORMAT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(CHANNEL_CONFIG)
                            .build())
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
            audioTrack.setVolume(volume);
            IkLog.d(TAG, "Audio engine prepared successfully");
            notifyReady();
        } catch (Exception e) {
            hasAudio = false;
            IkLog.e(TAG, "Audio preparation failed", e);
            notifyReady();
        }
    }

    public boolean isReady() {
        return prepared && !released;
    }

    public void play() {
        IkLog.d(TAG, "play() called, hasAudio=" + hasAudio + ", prepared=" + prepared);
        if (released) {
            IkLog.w(TAG, "Already released, cannot play");
            return;
        }
        if (!hasAudio || audioTrack == null) {
            IkLog.w(TAG, "No audio to play - skipping");
            return;
        }
        try {
            isPlaying = true;
            audioTrack.play();
            playbackThread = new Thread(this::decodeLoop, "AudioDecode");
            playbackThread.start();
            IkLog.d(TAG, "Audio playback started");
        } catch (Exception e) {
            isPlaying = false;
            IkLog.e(TAG, "CRASH in audio play()", e);
        }
    }

    private void decodeLoop() {
        IkLog.d(TAG, "Audio decodeLoop started");
        try {
            ByteBuffer[] inputBufs = audioDecoder.getInputBuffers();
            ByteBuffer[] outputBufs = audioDecoder.getOutputBuffers();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

            while (isPlaying && !released) {
                int inIdx = -1;
                try {
                    inIdx = audioDecoder.dequeueInputBuffer(1000);
                    if (Thread.interrupted()) break;
                } catch (Exception e) {
                    IkLog.e(TAG, "Audio: error dequeuing input", e);
                    break;
                }

                if (inIdx >= 0) {
                    ByteBuffer buf = null;
                    try {
                        buf = inputBufs[inIdx];
                    } catch (Exception e) {
                        IkLog.e(TAG, "Audio: error getting input buffer", e);
                        break;
                    }

                    if (buf == null) {
                        IkLog.w(TAG, "Audio: input buffer is null");
                        continue;
                    }

                    int size = 0;
                    try {
                        size = audioExtractor.readSampleData(buf, 0);
                    } catch (Exception e) {
                        IkLog.e(TAG, "Audio: error reading sample data", e);
                        break;
                    }

                    if (size < 0) {
                        try {
                            audioDecoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        } catch (Exception e) {
                            IkLog.e(TAG, "Audio: error queueing EOS", e);
                        }
                        break;
                    }

                    long pts = 0;
                    try {
                        pts = audioExtractor.getSampleTime();
                    } catch (Exception e) {
                        IkLog.e(TAG, "Audio: error getting sample time", e);
                    }

                    try {
                        audioDecoder.queueInputBuffer(inIdx, 0, size, pts, 0);
                    } catch (Exception e) {
                        IkLog.e(TAG, "Audio: error queueing input", e);
                        break;
                    }

                    try {
                        audioExtractor.advance();
                    } catch (Exception e) {
                        IkLog.e(TAG, "Audio: error advancing", e);
                        break;
                    }
                }

                int outIdx = -1;
                try {
                    outIdx = audioDecoder.dequeueOutputBuffer(info, 1000);
                    if (Thread.interrupted()) break;
                } catch (Exception e) {
                    IkLog.e(TAG, "Audio: error dequeuing output", e);
                    break;
                }

                if (outIdx >= 0) {
                    ByteBuffer rawBuf = null;
                    try {
                        rawBuf = outputBufs[outIdx];
                    } catch (Exception e) {
                        IkLog.e(TAG, "Audio: error getting output buffer", e);
                        try { audioDecoder.releaseOutputBuffer(outIdx, false); } catch (Exception ex) {}
                        break;
                    }

                    if (info.size > 0 && rawBuf != null) {
                        try {
                            mixVoiceOvers(rawBuf, info.presentationTimeUs, info.size);
                            audioTrack.write(rawBuf, info.size, AudioTrack.WRITE_BLOCKING);
                        } catch (Exception e) {
                            IkLog.e(TAG, "Audio: error writing to track", e);
                        }
                    }
                    try {
                        audioDecoder.releaseOutputBuffer(outIdx, false);
                    } catch (Exception e) {
                        IkLog.e(TAG, "Audio: error releasing output", e);
                    }
                }
            }
            IkLog.d(TAG, "Audio decodeLoop ended");
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH in audio decodeLoop", e);
        } finally {
            try {
                if (audioTrack != null) {
                    audioTrack.stop();
                    IkLog.d(TAG, "Audio track stopped");
                }
            } catch (Exception e) {
                IkLog.e(TAG, "Audio: error stopping track", e);
            }
        }
    }

    private void mixVoiceOvers(ByteBuffer outBuf, long ptsUs, int size) {
        if (voiceOvers.isEmpty() || released) return;
        try {
            short[] mixed = new short[size / 2];
            outBuf.order(ByteOrder.LITTLE_ENDIAN);
            ShortBuffer outShort = outBuf.asShortBuffer();
            outShort.rewind();
            outShort.get(mixed);

            for (VoiceOver vo : voiceOvers) {
                if (vo.decoder == null) continue;
                long relativeUs = ptsUs - vo.startOffsetMs * 1000L;
                if (relativeUs < 0) continue;
                short[] voSamples = vo.getSamples(relativeUs, mixed.length);
                if (voSamples == null) continue;
                float vol = vo.volume;
                for (int i = 0; i < mixed.length && i < voSamples.length; i++) {
                    int sample = (int) (mixed[i] + voSamples[i] * vol);
                    mixed[i] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, sample));
                }
            }

            ByteBuffer result = ByteBuffer.allocateDirect(size);
            result.order(ByteOrder.LITTLE_ENDIAN);
            result.asShortBuffer().put(mixed);
            outBuf.rewind();
            outBuf.put(result);
        } catch (Exception e) {
            IkLog.e(TAG, "Error mixing voice-overs", e);
        }
    }

    public void addVoiceOver(String path, float volume, long startOffsetMs) {
        if (released) return;
        IkLog.d(TAG, "addVoiceOver: " + path);
        try {
            VoiceOver vo = new VoiceOver(path, volume, startOffsetMs);
            vo.prepare(context);
            voiceOvers.add(vo);
        } catch (Exception e) {
            IkLog.e(TAG, "Failed to add voice-over", e);
        }
    }

    public void removeVoiceOver() {
        if (released) return;
        for (VoiceOver vo : voiceOvers) vo.release();
        voiceOvers.clear();
        IkLog.d(TAG, "Voice-overs removed");
    }

    public void startRecording(String outputPath) {
        if (released) return;
        if (recorder != null) stopRecording();
        recorder = new AudioRecorder();
        recorder.start(outputPath);
        IkLog.d(TAG, "Recording started: " + outputPath);
    }

    public void stopRecording() {
        if (released) return;
        if (recorder != null) {
            recorder.stop();
            recorder = null;
            IkLog.d(TAG, "Recording stopped");
        }
    }

    public void pause() {
        IkLog.d(TAG, "pause() called");
        if (released) return;
        isPlaying = false;
        if (playbackThread != null) {
            playbackThread.interrupt();
            try { playbackThread.join(500); } catch (InterruptedException ignored) {}
            playbackThread = null;
        }
        if (audioTrack != null) {
            try { audioTrack.pause(); } catch (Exception e) {
                IkLog.e(TAG, "Error pausing audio track", e);
            }
        }
    }

    public void seekTo(long positionMs) {
        if (released) return;
        if (audioExtractor != null && hasAudio) {
            try {
                audioExtractor.seekTo(positionMs * 1000, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
            } catch (Exception e) {
                IkLog.e(TAG, "Error seeking audio", e);
            }
        }
        if (audioDecoder != null) {
            try { audioDecoder.flush(); } catch (Exception e) {
                IkLog.e(TAG, "Error flushing audio decoder", e);
            }
        }
    }

    public void setVolume(float vol) {
        if (released) return;
        volume = vol;
        if (audioTrack != null) {
            try { audioTrack.setVolume(vol); } catch (Exception e) {
                IkLog.e(TAG, "Error setting audio volume", e);
            }
        }
    }

    public void release() {
        IkLog.d(TAG, "release() called");
        if (released) {
            IkLog.w(TAG, "Already released");
            return;
        }
        released = true;
        isPlaying = false;

        stopRecording();
        removeVoiceOver();

        if (playbackThread != null) {
            playbackThread.interrupt();
            try { playbackThread.join(500); } catch (InterruptedException ignored) {}
            playbackThread = null;
        }

        if (audioDecoder != null) {
            try { audioDecoder.stop(); } catch (Exception ignored) {}
            try { audioDecoder.release(); } catch (Exception ignored) {}
            audioDecoder = null;
        }

        if (audioExtractor != null) {
            try { audioExtractor.release(); } catch (Exception ignored) {}
            audioExtractor = null;
        }

        if (audioTrack != null) {
            try { audioTrack.stop(); } catch (Exception ignored) {}
            try { audioTrack.release(); } catch (Exception ignored) {}
            audioTrack = null;
        }

        prepared = false;
        hasAudio = false;
        IkLog.d(TAG, "AudioEngine fully released");
    }

    public boolean hasAudio() {
        return hasAudio;
    }

    public MediaExtractor getAudioExtractor() {
        return audioExtractor;
    }

    public int getAudioTrackIndex() {
        return audioTrackIndex;
    }

    // ── Inner VoiceOver class ──────────────────────────────────────────
    private static class VoiceOver {
        private static final int MAX_CACHE_SAMPLES = 44100 * 2;

        String path;
        float volume;
        long startOffsetMs;
        MediaExtractor extractor;
        MediaCodec decoder;
        int trackIndex;
        ByteBuffer[] decInBufs, decOutBufs;
        MediaCodec.BufferInfo decInfo = new MediaCodec.BufferInfo();
        short[] bufferCache = null;
        int cacheSampleCount = 0;
        long cacheStartTimeUs = 0;

        VoiceOver(String p, float v, long o) {
            path = p;
            volume = v;
            startOffsetMs = o;
        }

        void prepare(Context ctx) {
            try {
                extractor = new MediaExtractor();
                extractor.setDataSource(ctx, Uri.parse(path), null);
                trackIndex = -1;
                for (int i = 0; i < extractor.getTrackCount(); i++) {
                    MediaFormat fmt = extractor.getTrackFormat(i);
                    String mime = fmt.getString(MediaFormat.KEY_MIME);
                    if (mime != null && mime.startsWith("audio/")) {
                        trackIndex = i;
                        break;
                    }
                }
                if (trackIndex < 0) return;
                extractor.selectTrack(trackIndex);
                MediaFormat fmt = extractor.getTrackFormat(trackIndex);
                decoder = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));
                decoder.configure(fmt, null, null, 0);
                decoder.start();
                decInBufs = decoder.getInputBuffers();
                decOutBufs = decoder.getOutputBuffers();
                if (startOffsetMs > 0) {
                    extractor.seekTo(startOffsetMs * 1000, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                }
                cacheStartTimeUs = startOffsetMs * 1000L;
            } catch (IOException e) {
                IkLog.e(TAG, "VO prepare failed", e);
            }
        }

        short[] getSamples(long relativeUs, int lengthSamples) {
            if (decoder == null) return new short[lengthSamples];
            try {
                ensureCache(relativeUs + lengthSamples * 1000000L / SAMPLE_RATE);
                if (bufferCache == null || cacheSampleCount == 0) return new short[lengthSamples];

                long startUs = Math.max(relativeUs, 0);
                int startSample = (int) ((startUs / 1000000.0) * SAMPLE_RATE);
                int len = Math.min(lengthSamples, cacheSampleCount - startSample);
                if (len <= 0) return new short[lengthSamples];

                short[] result = new short[lengthSamples];
                System.arraycopy(bufferCache, startSample, result, 0, len);
                return result;
            } catch (Exception e) {
                IkLog.e(TAG, "VO getSamples error", e);
                return new short[lengthSamples];
            }
        }

        private void ensureCache(long targetTimeUs) {
            if (bufferCache != null && cacheSampleCount >= MAX_CACHE_SAMPLES) {
                return;
            }

            try {
                while (bufferCache == null || cacheSampleCount < (int) (targetTimeUs * SAMPLE_RATE / 1000000L)) {
                    int inIdx = decoder.dequeueInputBuffer(1000);
                    if (Thread.interrupted() || inIdx < 0) {
                        try { Thread.sleep(1); } catch (InterruptedException e) { break; }
                        continue;
                    }

                    ByteBuffer buf = decInBufs[inIdx];
                    int size = extractor.readSampleData(buf, 0);
                    if (size < 0) {
                        decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        break;
                    }
                    long pts = extractor.getSampleTime();
                    decoder.queueInputBuffer(inIdx, 0, size, pts, 0);
                    extractor.advance();

                    int outIdx = decoder.dequeueOutputBuffer(decInfo, 1000);
                    if (outIdx >= 0) {
                        ByteBuffer rawBuf = decOutBufs[outIdx];
                        if (decInfo.size > 0) {
                            short[] newSamples = new short[decInfo.size / 2];
                            rawBuf.order(ByteOrder.LITTLE_ENDIAN);
                            rawBuf.asShortBuffer().get(newSamples);

                            if (bufferCache == null) {
                                bufferCache = newSamples;
                                cacheSampleCount = newSamples.length;
                                cacheStartTimeUs = pts;
                            } else {
                                if (cacheSampleCount + newSamples.length > MAX_CACHE_SAMPLES) {
                                    int keepSamples = MAX_CACHE_SAMPLES - newSamples.length;
                                    short[] tmp = new short[keepSamples + newSamples.length];
                                    System.arraycopy(bufferCache, cacheSampleCount - keepSamples, tmp, 0, keepSamples);
                                    System.arraycopy(newSamples, 0, tmp, keepSamples, newSamples.length);
                                    bufferCache = tmp;
                                    cacheSampleCount = tmp.length;
                                    cacheStartTimeUs += (keepSamples * 1000000L) / SAMPLE_RATE;
                                } else {
                                    short[] tmp = new short[cacheSampleCount + newSamples.length];
                                    System.arraycopy(bufferCache, 0, tmp, 0, cacheSampleCount);
                                    System.arraycopy(newSamples, 0, tmp, cacheSampleCount, newSamples.length);
                                    bufferCache = tmp;
                                    cacheSampleCount = tmp.length;
                                }
                            }
                        }
                        decoder.releaseOutputBuffer(outIdx, false);
                        if ((decInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                    }
                }
            } catch (Exception e) {
                IkLog.e(TAG, "VO ensureCache error", e);
            }
        }

        void release() {
            if (decoder != null) {
                try { decoder.stop(); } catch (Exception ignored) {}
                try { decoder.release(); } catch (Exception ignored) {}
                decoder = null;
            }
            if (extractor != null) {
                try { extractor.release(); } catch (Exception ignored) {}
                extractor = null;
            }
            bufferCache = null;
            cacheSampleCount = 0;
        }
    }
}