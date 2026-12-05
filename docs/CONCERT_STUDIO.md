# Concert Studio — source preview

Based on the uploaded AeroPlayer source at `8e512197908602bf6023ec46fb479dcc3d1eccc5`. The app still uses `com.peach.aeroplayer` (the debug APK uses `com.peach.aeroplayer.debug`). No additional Room migration was needed: this work uses the existing v7 tables. This ZIP contains source, not an APK or a trained model.

## Try it

1. Build the debug APK with Android Studio/JDK 21 and the Android SDK platform for `compileSdk = 37`, or on GitHub run **Actions → AeroPlayer debug APK → Run workflow**. Select the Whisper option to include the experimental native engine. Download the **AeroPlayer-debug** artifact once the workflow passes. Locally built and CI debug APKs may have different signing certificates.
2. In AeroPlayer, open **Settings → Concert Studio → Open concert file**. Pick an audio or video file you can access through Android's file picker. The normal library is not replaced; Studio has its own foreground player.
3. Use **Song / Video** when the file has compatible audio and video tracks. Tap **Mark a song**, set the start and end on the timeline, and preview or loop the selection. Use zoom and the nudge controls for precision. The timeline shows a ruler when waveform data is unavailable.
4. Save the chapter. Choose **Save as standalone song clip** to make it playable from Studio independently, or choose **Download trimmed clip offline** to write just the audio slice. **Keep entire concert offline** retains the original audio/video in app-private storage. Full copies preserve chapter identity. Copy and export jobs are tied to the Studio screen; keep it open during the operation.
5. In **Saved chapters & clips**, add playable clips to **clip playlists**. These are Studio playlists, separate from the main AeroPlayer library playlists. Open the original concert to see chapter marks and jump directly to a song.
6. **Link song** lets you pick a studio track already in your AeroPlayer local library. Options lets you disable suggestions or change their count (1–10). Qualified playback, whether inside the whole concert or from a clip, contributes to local stats. Seeking or pausing does not add listened coverage. Replay from the start begins a new pass; repeatedly scrubbing the same section does not. Linking applies to subsequent plays, not past history. Unlinked chapters retain their own title in song statistics.

## Word-synced lyrics

Open a playable clip. **Import LRC** accepts a timestamped LRC or Enhanced LRC you supply. Timestamps must be relative to the start of the clip. The saved lyrics view highlights supported word timestamps and follows the active line.

The optional arm64 engine uses Whisper Large-v3 **full F16**. From a clip, open **Generate synced lyrics**, follow the model download link, then choose the downloaded `ggml-large-v3.bin`. Its size and SHA-256 are verified before installation; the model is not bundled. You can delete your Downloads copy after installation to reclaim space. Once installed, generation needs no network. Leave the lyrics box blank for transcription, or paste lyrics to match them against the recognized words. The latter is a transcript-matching method, not a dedicated forced aligner. Incomplete matches may fall back to line timing or return an error without replacing your saved lyrics. There is no vocal-isolation model in this version, and timing quality, runtime and heat have not been tested on the Poco X7 Pro. Use a single song up to ten minutes. Keep Studio open while generation is running.

### Local build with Whisper

Install Android NDK `28.2.13676358` and CMake `3.22.1` through SDK Manager. Then, from the project root:

```sh
git clone --depth 1 --branch v1.8.3 https://github.com/ggml-org/whisper.cpp.git app/src/main/cpp/vendor/whisper.cpp
./gradlew :app:testDebugUnitTest :app:assembleDebug -Ppixelplayer.enableAbiSplits=false -Paeroplayer.enableConcertWhisper=true
```

On Windows use `gradlew.bat` and quote each `-P…` argument. Without the Whisper build flag, all Studio media and manual lyric features remain available. The native inference engine is arm64-only; the model is installed separately on the phone. If you distribute a native-enabled APK, retain the upstream MIT notices and provide the corresponding dependency source along with this GPL project.

## Provider features in this preview

- **YouTube Music & Bilibili links** saves and opens validated links in the official app or browser. YouTube Music playlist CSVs from Google Takeout can be imported as links only. No accounts, passwords, or session cookies are requested or collected.
- In-app catalog streaming, direct provider downloads, account/library sync, copying official YouTube Music offline audio, and reporting YouTube Music history or badges are **not implemented**. A local alias changes only AeroPlayer's own stats. No provider listening telemetry is sent.
- Imported media, generated lyrics and local aliasing work on material you provide; they are not permission to redistribute copyrighted media.

## Verification and release checklist

Static delimiter, XML/YAML, and Room-v7 SQLite query smoke checks passed. The Gradle command could not start in the source-packaging environment because no Java executable was installed. The Android build and device behavior still need testing with the supplied workflow or local SDK. New JVM tests cover rendered playback coverage, Enhanced LRC round-trip/matching, and provider link/CSV parsing. Check the following on a debug APK before replacing a daily build:

- Open a local MP4; switch audio/video without losing position. Pause, seek, resize and leave/reopen Studio.
- Save a nonoverlapping chapter; check it appears at the exact seekbar range. Confirm a short clip counts once and seeking across a long chapter does not add a play.
- Save an audio clip and a full offline copy, turn on airplane mode, and play both. Confirm the original file is untouched when deleting a copy.
- Create a Studio playlist with two clips and verify playback moves to the second at the first clip's end. Link a clip to a studio track and verify local statistics.
- Import an Enhanced LRC with two timed words. On an arm64 native build, test the checked F16 model on a short track first, including cancellation and a bad model file. Check device memory and timestamp quality before trying long clips.
