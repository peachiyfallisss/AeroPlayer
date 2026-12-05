// Keep non-arm64 variants buildable; Kotlin never loads the library on those devices.
extern "C" int aeroplayer_whisper_arm64_only() { return 0; }
