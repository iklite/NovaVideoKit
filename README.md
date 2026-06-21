# 🎬 NovaVideoKit

**GPU‑Powered Video Engine for Android**  
*Pure Java · No JNI · All Shaders Embedded · API 23 → 36*

---

> **Built by David Wilson Okere** · [@iklite](https://github.com/iklite)  
> **Project started:** June 2, 2026 — GMT+1  

---

## ✨ What is NovaVideoKit?

**NovaVideoKit** is not just another video player.  
It is a **real‑time GPU‑accelerated video processing engine** wrapped in a one‑line Android View.

Every single shader lives **inside the Java class that uses it** — no external files, no assets, no JNI, no FFmpeg.  
Add voice‑overs, subtitles, and 20+ cinematic effects to any video, then export it all to a new MP4 — all from a clean, pure‑Java API.

The demo app, **Nova Reel**, showcases the engine with a beautiful Material Design interface, fragment‑based navigation, and a live audio spectrum visualiser while recording voice‑overs.

---

## 🔥 Why it’s revolutionary

- 🧠 **All shaders are embedded** – filter classes carry their own GLSL code as strings.
- 🚀 **Zero JNI** – everything runs on the Android SDK and OpenGL ES 2.0.
- 🎨 **20+ built‑in GPU filters** – grayscale, sepia, blur, vignette, chroma key, kaleidoscope, glitch, and more.
- 🖊️ **Real‑time subtitle rendering** – SRT subtitles rendered directly on the GPU.
- 🎤 **Voice‑over recording & mixing** – record while watching, mix audio in real time.
- 📤 **GPU‑accelerated export** – bake effects, subtitles, and mixed audio into a new MP4.
- 📊 **Live audio spectrum** – switch between bar and line charts during voice‑over recording.
- ⚙️ **Minimal API surface** – just a few lines to play, filter, and export.

---

## 📱 Nova Reel – the demo app

Nova Reel is a full Android app included in this repository that demonstrates everything the engine can do.

| Tab | What it does |
|-----|--------------|
| 🎬 **Player** | Play video, toggle grayscale & vignette on the fly |
| 🎛️ **Filters** | Turn on/off any of the 20+ shader‑powered effects |
| 💾 **Export** | Export the processed video with one tap |
| 🎙️ **Voice Over** | Record voice‑over, watch live audio spectrum (bar/line chart) |

---

## 📂 Repository structure

```

NovaVideoKit/
├── library/                ← The NovaVideoKit engine (Android Library)
│   └── src/main/java/com/ikechi/studio/novavideo/
│       ├── NovaVideoView.java
│       ├── core/            (Engine, Renderer, RenderChain, Clock)
│       ├── filters/         (20+ filter classes with embedded shaders)
│       ├── audio/           (AudioEngine + AudioRecorder)
│       ├── subtitle/        (Pure‑Java SRT parser)
│       ├── export/          (VideoExporter for GPU‑accelerated export)
│       ├── graph/           (ShaderGraph – save/load filter chains)
│       └── utils/           (ShaderUtils)
├── app/                    ← Nova Reel demo application
│   └── src/main/java/com/ikechi/studio/novareel/
│       ├── MainActivity.java
│       ├── PlayerFragment.java
│       ├── FilterGalleryFragment.java
│       ├── ExportFragment.java
│       ├── VoiceOverFragment.java
│       └── audio/           (SimpleFFT for live spectrum)
├── IkLog.java              ← Logging utility (original package com.ikechi.studio)
└── README.md

```

---

## 🚀 Quick start

1. **Clone the repository**
   ```bash
   git clone https://github.com/iklite/NovaVideoView.git
```

1. Open in Android Studio (or your favourite IDE)
2. Place a test video on your device at /sdcard/test.mp4 (or update the path in PlayerFragment.java)
3. Build & run the app module
4. Play, add filters, record voice‑over, export – all in real time

---

📦 Add NovaVideoKit to your own project

Step 1: Add the JitPack repository

```groovy
// settings.gradle
repositories {
    maven { url 'https://jitpack.io' }
}
```

Step 2: Add the dependency

```groovy
// app/build.gradle
dependencies {
    implementation 'com.github.iklite:NovaVideoKit:1.0.0'
}
```

🧪 Simple usage

```java
NovaVideoView nova = findViewById(R.id.nova_video_view);

// Play a video
nova.setVideoPath("/sdcard/video.mp4");
nova.play();

// Add a real‑time GPU filter
nova.addFilter(new GrayscaleFilter());

// Load subtitles
nova.setSubtitleFile("/sdcard/subtitles.srt");

// Record a voice‑over and mix it
nova.addVoiceOver("/sdcard/voice.mp3", 0.8f, 2000);

// Export everything to a new MP4
nova.exportToFile("/sdcard/final.mp4", new VideoExporter.ExportCallback() {
    @Override public void onProgress(int percent) { }
    @Override public void onComplete(String path) { /* done! */ }
    @Override public void onError(Exception e) { /* handle */ }
});
```

No JNI, no external shader files. Everything is ready to run.

---

🎨 Available filters (all shaders embedded)

Filter Adjustable
GrayscaleFilter –
SepiaFilter intensity
InvertFilter –
BrightnessContrastFilter brightness, contrast
SaturationFilter saturation
VignetteFilter size, darkness
GaussianBlurFilter radius
SharpenFilter amount
PixelateFilter block size
EdgeDetectionFilter threshold
ChromaKeyFilter key color, tolerance
MirrorFilter horizontal / vertical
FlipFilter –
RotateFilter angle (0, 90, 180, 270)
CropFilter crop rect
FadeFilter alpha
OverlayBlendFilter overlay bitmap, opacity
ColorMatrixFilter 4×4 matrix
KaleidoscopeFilter segments
GlitchFilter strength, seed

All filters extend BaseVideoFilter and can be chained, saved to JSON, and shared.

---

📝 Requirements

· Android API 23+ (Marshmallow) → 36
· No third‑party native libraries
· OpenGL ES 2.0 (available on virtually all Android devices)

---

🧠 Future plans (aka “What makes this even more revolutionary?”)

· AI‑powered effects – style transfer, background removal, super‑resolution (using TensorFlow Lite GPU delegate).
· Visual shader node editor – drag‑and‑drop filter graph, real‑time preview.
· Community filter marketplace – share and import filter chains via JSON.
· Live streaming with effects – output processed video as a virtual camera.
· VR / 360° video support – already architecturally possible.

---

👨‍💻 Author

David Wilson Okere
GitHub: @iklite
Project: NovaVideoKit
Built with passion, GMT+1, June 2026

---

📄 License

```
MIT License

Copyright (c) 2026 David Wilson Okere

Permission is hereby granted, free of charge, to any person obtaining a copy…
```

(Full license text in LICENSE)

---
#Note that this project is still under development and therefore not yet functional, your assistance is required and appreciated for making this project a reality, therefore your contributions are welcome.
This notice will remain until the project is functional.
Thanks.

⭐ Star this repo if you find it interesting!
Let’s change how video is processed on Android.
