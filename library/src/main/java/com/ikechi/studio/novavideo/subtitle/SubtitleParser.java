package com.ikechi.studio.novavideo.subtitle;

import com.ikechi.studio.IkLog;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure‑Java .srt subtitle parser.
 * Thread‑safe after construction (immutable).
 */
public class SubtitleParser {

    private static final String TAG = "SubtitleParser";
    private final List<SubtitleEntry> entries = new ArrayList<>();

    // Regex for "HH:MM:SS,mmm --> HH:MM:SS,mmm" (with optional spaces)
    private static final Pattern TIMESTAMP_LINE =
            Pattern.compile("(\\d{2}):(\\d{2}):(\\d{2})[,\\.](\\d{3})\\s*-->\\s*(\\d{2}):(\\d{2}):(\\d{2})[,\\.](\\d{3})");

    /**
     * Load and parse an SRT file.
     *
     * @param srtFilePath absolute path to the .srt file
     */
    public SubtitleParser(String srtFilePath) {
        parse(srtFilePath);
    }

    private void parse(String path) {
        try (BufferedReader reader = new BufferedReader(new FileReader(path))) {
            String line;
            SubtitleEntry currentEntry = null;
            StringBuilder textBuilder = new StringBuilder();

            while ((line = reader.readLine()) != null) {
                line = line.trim();

                // Skip empty lines
                if (line.isEmpty()) {
                    if (currentEntry != null) {
                        currentEntry.text = textBuilder.toString().trim();
                        entries.add(currentEntry);
                        currentEntry = null;
                        textBuilder.setLength(0);
                    }
                    continue;
                }

                // Check if this is a timestamp line
                Matcher matcher = TIMESTAMP_LINE.matcher(line);
                if (matcher.matches()) {
                    // If we already have an entry without a timestamp, discard it (malformed)
                    long start = timeToMs(matcher.group(1), matcher.group(2), matcher.group(3), matcher.group(4));
                    long end   = timeToMs(matcher.group(5), matcher.group(6), matcher.group(7), matcher.group(8));
                    currentEntry = new SubtitleEntry(start, end, "");
                    continue;
                }

                // If we reach here, it's either an index number or subtitle text.
                // Skip pure numeric lines (the subtitle index)
                if (line.matches("\\d+")) {
                    continue;
                }

                // Otherwise, it's subtitle text (can be multiple lines)
                if (currentEntry != null) {
                    if (textBuilder.length() > 0) {
                        textBuilder.append("\n");
                    }
                    textBuilder.append(line);
                }
            }

            // Don't forget the last entry if the file didn't end with a blank line
            if (currentEntry != null) {
                currentEntry.text = textBuilder.toString().trim();
                entries.add(currentEntry);
            }

            IkLog.d(TAG, "Parsed " + entries.size() + " subtitles from " + path);
        } catch (IOException e) {
            IkLog.e(TAG, "Failed to parse subtitle file: " + path, e);
        }
    }

    /**
     * Find subtitle text at a given playback position.
     *
     * @param positionMs current video position in milliseconds
     * @return subtitle text, or null if none
     */
    public String getSubtitle(long positionMs) {
        for (SubtitleEntry entry : entries) {
            if (positionMs >= entry.startMs && positionMs <= entry.endMs) {
                return entry.text;
            }
        }
        return null;
    }

    /** Total number of parsed subtitles. */
    public int size() {
        return entries.size();
    }

    // ─── helper methods ──────────────────────────────────────────────

    private long timeToMs(String hh, String mm, String ss, String mmm) {
        int hours = Integer.parseInt(hh);
        int minutes = Integer.parseInt(mm);
        int seconds = Integer.parseInt(ss);
        int millis = Integer.parseInt(mmm);
        return (hours * 3600L + minutes * 60L + seconds) * 1000L + millis;
    }

    // ─── internal data class ─────────────────────────────────────────

    private static class SubtitleEntry {
        final long startMs;
        final long endMs;
        String text;

        SubtitleEntry(long start, long end, String text) {
            this.startMs = start;
            this.endMs = end;
            this.text = text;
        }
    }
}