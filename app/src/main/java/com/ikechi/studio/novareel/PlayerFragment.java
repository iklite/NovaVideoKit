package com.ikechi.studio.novareel;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.ikechi.studio.novavideo.NovaVideoView;
import com.ikechi.studio.novavideo.core.PlayerStateListener;
import com.ikechi.studio.novavideo.filters.GrayscaleFilter;
import com.ikechi.studio.novavideo.filters.VignetteFilter;
import com.ikechi.studio.IkLog;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public class PlayerFragment extends Fragment {

    private static final String TAG = "PlayerFragment";
    private static final int REQUEST_VIDEO = 1001;
    private static final int REQUEST_SUBTITLE = 1002;
    private static final int REQUEST_VOICEOVER = 1003;
    private static final int MAX_DISPLAY_NAME_LENGTH = 28;

    private NovaVideoView nova;
    private boolean isPlaying = false;

    private Button playPause;
    private CheckBox cbGray, cbVignette;
    private Button btnPickVideo, btnPickSubtitle, btnPickVoiceOver;
    private TextView statusText;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        IkLog.d(TAG, "onCreateView started");

        // Step 1: Inflate layout
        View v;
        try {
            v = inflater.inflate(R.layout.fragment_player, container, false);
            IkLog.d(TAG, "fragment_player inflated successfully");
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: Failed to inflate fragment_player.xml", e);
            return null;
        }

        // Step 2: Find container
        FrameLayout novaContainer;
        try {
            novaContainer = v.findViewById(R.id.nova_video_container);
            if (novaContainer == null) {
                IkLog.e(TAG, "CRASH: nova_video_container not found");
                return v;
            }
            IkLog.d(TAG, "nova_video_container found");
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: finding nova_video_container", e);
            return v;
        }

        // Step 3: Create NovaVideoView
        try {
            IkLog.d(TAG, "Creating NovaVideoView...");
            nova = new NovaVideoView(requireContext());
            IkLog.d(TAG, "NovaVideoView created successfully");
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: Creating NovaVideoView", e);
            return v;
        }

        // Step 3b: Set up the state listener for UI feedback
        try {
            nova.getEngine().setPlayerStateListener(new PlayerStateListener() {
                @Override
                public void onRendererReady() {
                    IkLog.d(TAG, "STATE: Renderer ready");
                }

                @Override
                public void onDecoderReady() {
                    IkLog.d(TAG, "STATE: Decoder ready");
                }

                @Override
                public void onAudioReady() {
                    IkLog.d(TAG, "STATE: Audio ready");
                }

                @Override
                public void onEngineReady() {
                    IkLog.d(TAG, "STATE: Engine fully ready — video can play now");
                    runOnUiThread(() -> {
                        if (statusText != null) {
                            statusText.setText("Ready to play");
                        }
                    });
                }

                @Override
                public void onPlaybackStarted() {
                    IkLog.d(TAG, "STATE: Playback started");
                    runOnUiThread(() -> {
                        if (statusText != null) {
                            statusText.setText("Playing...");
                        }
                    });
                }

                @Override
                public void onFrameRendered(int frameCount) {
                    // Called every 30 frames — too frequent for UI updates
                }

                @Override
                public void onPlaybackPaused() {
                    IkLog.d(TAG, "STATE: Playback paused");
                    runOnUiThread(() -> {
                        if (statusText != null) {
                            statusText.setText("Paused");
                        }
                    });
                }

                @Override
                public void onPlaybackComplete() {
                    IkLog.d(TAG, "STATE: Playback complete");
                    runOnUiThread(() -> {
                        if (statusText != null) {
                            statusText.setText("Playback finished");
                        }
                        if (playPause != null) {
                            playPause.setText(R.string.play);
                        }
                    });
                    isPlaying = false;
                }

                @Override
                public void onError(String component, String message) {
                    IkLog.e(TAG, "STATE ERROR: " + component + " - " + message);
                    runOnUiThread(() -> {
                        if (statusText != null) {
                            statusText.setText("Error: " + message);
                        }
                    });
                }

                @Override
                public void onEngineReleased() {
                    IkLog.d(TAG, "STATE: Engine released");
                }

                @Override
                public void onPerformanceMetrics(float fps, float javaHeapMB, float nativeHeapMB, int glTextureCount) {
                    runOnUiThread(() -> {
                        if (statusText != null) {
                            String current = statusText.getText().toString();
                            // Only update if we're in playing state
                            if (current.startsWith("Playing") || current.startsWith("FPS")) {
                                statusText.setText(String.format("FPS: %.0f | Mem: %.0f MB", fps, javaHeapMB));
                            }
                        }
                    });
                }
            });
            IkLog.d(TAG, "PlayerStateListener set up");
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: Setting up PlayerStateListener", e);
        }

        // Step 4: Add to container
        try {
            novaContainer.addView(nova, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
            IkLog.d(TAG, "NovaVideoView added to container");
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: Adding NovaVideoView to container", e);
            return v;
        }

        // Step 5: Find other views
        try {
            playPause = v.findViewById(R.id.btn_play_pause);
            cbGray = v.findViewById(R.id.cb_grayscale);
            cbVignette = v.findViewById(R.id.cb_vignette);
            SeekBar seekBar = v.findViewById(R.id.seekbar);
            btnPickVideo = v.findViewById(R.id.btn_pick_video);
            btnPickSubtitle = v.findViewById(R.id.btn_pick_subtitle);
            btnPickVoiceOver = v.findViewById(R.id.btn_pick_voiceover);
            statusText = v.findViewById(R.id.status_text);
            IkLog.d(TAG, "All views found");
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: finding views", e);
            return v;
        }

        // Step 6: Set up listeners
        try {
            playPause.setOnClickListener(btn -> {
                if (nova == null) return;
                if (isPlaying) {
                    nova.pause();
                    playPause.setText(R.string.play);
                } else {
                    nova.play();
                    playPause.setText(R.string.pause);
                }
                isPlaying = !isPlaying;
            });

            cbGray.setOnCheckedChangeListener((btn, checked) -> {
                if (nova == null) return;
                if (checked) nova.addFilter(new GrayscaleFilter());
                else {
                    GrayscaleFilter f = nova.findFilter(GrayscaleFilter.class);
                    if (f != null) nova.removeFilter(f);
                }
            });

            cbVignette.setOnCheckedChangeListener((btn, checked) -> {
                if (nova == null) return;
                if (checked) nova.addFilter(new VignetteFilter());
                else {
                    VignetteFilter f = nova.findFilter(VignetteFilter.class);
                    if (f != null) nova.removeFilter(f);
                }
            });

            btnPickVideo.setOnClickListener(view -> openFilePicker("video/*", REQUEST_VIDEO));
            btnPickSubtitle.setOnClickListener(view -> openFilePicker("text/*", REQUEST_SUBTITLE));
            btnPickVoiceOver.setOnClickListener(view -> openFilePicker("audio/*", REQUEST_VOICEOVER));

            IkLog.d(TAG, "All listeners set up");
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: setting up listeners", e);
            return v;
        }

        IkLog.d(TAG, "onCreateView completed successfully");
        return v;
    }

    private void openFilePicker(String mimeType, int requestCode) {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType(mimeType);
            startActivityForResult(intent, requestCode);
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: openFilePicker", e);
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        try {
            if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) return;
            Uri uri = data.getData();
            switch (requestCode) {
                case REQUEST_VIDEO:  loadVideoFromUri(uri); break;
                case REQUEST_SUBTITLE: loadSubtitleFromUri(uri); break;
                case REQUEST_VOICEOVER: loadVoiceOverFromUri(uri); break;
            }
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: onActivityResult", e);
        }
    }

    private void loadVideoFromUri(Uri uri) {
        try {
            if (nova == null) return;
            File internalFile = copyUriToInternal(uri, "input_video.mp4");
            if (internalFile != null) {
                nova.setVideoPath(internalFile.getAbsolutePath());
                String displayName = getDisplayName(uri, "Video");
                runOnUiThread(() -> {
                    if (statusText != null) {
                        statusText.setText("Video: " + displayName);
                    }
                });
            } else {
                runOnUiThread(() -> {
                    if (statusText != null) {
                        statusText.setText("Failed to copy video file.");
                    }
                });
            }
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: loadVideoFromUri", e);
        }
    }

    private void loadSubtitleFromUri(Uri uri) {
        try {
            if (nova == null) return;
            File internalFile = copyUriToInternal(uri, "subtitle.srt");
            if (internalFile != null) {
                nova.setSubtitleFile(internalFile.getAbsolutePath());
                String displayName = getDisplayName(uri, "Subtitle");
                runOnUiThread(() -> {
                    if (statusText != null) {
                        statusText.setText("Subtitle: " + displayName);
                    }
                });
            } else {
                runOnUiThread(() -> {
                    if (statusText != null) {
                        statusText.setText("Failed to copy subtitle file.");
                    }
                });
            }
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: loadSubtitleFromUri", e);
        }
    }

    private void loadVoiceOverFromUri(Uri uri) {
        try {
            if (nova == null) return;
            File internalFile = copyUriToInternal(uri, "voiceover.mp3");
            if (internalFile != null) {
                nova.addVoiceOver(internalFile.getAbsolutePath(), 1.0f, 0L);
                String displayName = getDisplayName(uri, "Voice-over");
                runOnUiThread(() -> {
                    if (statusText != null) {
                        statusText.setText("Voice-over: " + displayName);
                    }
                });
            } else {
                runOnUiThread(() -> {
                    if (statusText != null) {
                        statusText.setText("Failed to copy voice-over file.");
                    }
                });
            }
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: loadVoiceOverFromUri", e);
        }
    }

    /**
     * Copies a content URI to the app's internal storage.
     * Returns the File, or null on failure.
     */
    private File copyUriToInternal(Uri sourceUri, String fileName) {
        try {
            InputStream in = requireActivity().getContentResolver().openInputStream(sourceUri);
            if (in == null) return null;
            File outFile = new File(requireActivity().getFilesDir(), fileName);
            FileOutputStream out = new FileOutputStream(outFile);
            byte[] buffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = in.read(buffer)) != -1) {
                out.write(buffer, 0, bytesRead);
            }
            out.close();
            in.close();
            return outFile;
        } catch (Exception e) {
            IkLog.e(TAG, "copyUriToInternal failed", e);
            return null;
        }
    }

    /**
     * Resolves a content URI to a human‑readable file name.
     * Falls back to the last path segment if the display name can't be resolved.
     *
     * @param uri         The content URI from the file picker
     * @param defaultName Fallback name used if resolution fails entirely
     * @return A display name truncated with ellipsis if too long
     */
    private String getDisplayName(Uri uri, String defaultName) {
        String name = null;
        try {
            android.content.ContentResolver resolver = requireActivity().getContentResolver();
            android.database.Cursor cursor = resolver.query(uri, null, null, null, null);
            if (cursor != null) {
                int nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    name = cursor.getString(nameIndex);
                }
                cursor.close();
            }
        } catch (Exception e) {
            IkLog.w(TAG, "Failed to query display name: " + e.getMessage());
        }

        if (name == null || name.isEmpty()) {
            name = uri.getLastPathSegment();
        }
        if (name == null || name.isEmpty()) {
            name = defaultName;
        }

        // Truncate with ellipsis if too long
        if (name.length() > MAX_DISPLAY_NAME_LENGTH) {
            name = name.substring(0, MAX_DISPLAY_NAME_LENGTH - 3) + "...";
        }

        return name;
    }

    /**
     * Helper to safely run code on the UI thread.
     */
    private void runOnUiThread(Runnable action) {
        if (getActivity() != null) {
            getActivity().runOnUiThread(action);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        try {
            if (nova != null) {
                nova.releaseView();
                nova = null;
            }
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: onDestroyView", e);
        }
    }
}