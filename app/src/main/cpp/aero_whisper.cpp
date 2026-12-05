#include <jni.h>
#include <whisper.h>
#include <atomic>
#include <algorithm>
#include <memory>
#include <new>
#include <sstream>
#include <vector>

extern "C" JNIEXPORT jlong JNICALL
Java_com_peach_aeroplayer_data_concert_NativeConcertWhisper_createCancellation(JNIEnv *, jobject) {
    return reinterpret_cast<jlong>(new(std::nothrow) std::atomic_bool(false));
}
extern "C" JNIEXPORT void JNICALL
Java_com_peach_aeroplayer_data_concert_NativeConcertWhisper_cancel(JNIEnv *, jobject, jlong handle) {
    reinterpret_cast<std::atomic_bool *>(handle)->store(true, std::memory_order_relaxed);
}
extern "C" JNIEXPORT void JNICALL
Java_com_peach_aeroplayer_data_concert_NativeConcertWhisper_disposeCancellation(JNIEnv *, jobject, jlong handle) {
    delete reinterpret_cast<std::atomic_bool *>(handle);
}
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_peach_aeroplayer_data_concert_NativeConcertWhisper_infer(JNIEnv *env, jobject, jstring model,
        jfloatArray input, jlong handle, jint threads) {
    try {
        auto *cancel = reinterpret_cast<std::atomic_bool *>(handle);
        if (!cancel || cancel->load(std::memory_order_relaxed)) return nullptr;
        auto cp = whisper_context_default_params();
        cp.use_gpu = false;
        cp.flash_attn = false;
        cp.dtw_token_timestamps = true;
        cp.dtw_aheads_preset = WHISPER_AHEADS_LARGE_V3;
        const char *path = env->GetStringUTFChars(model, nullptr);
        if (!path) return nullptr;
        auto *raw = whisper_init_from_file_with_params(path, cp);
        env->ReleaseStringUTFChars(model, path);
        std::unique_ptr<whisper_context, decltype(&whisper_free)> ctx(raw, whisper_free);
        if (!ctx || cancel->load(std::memory_order_relaxed)) return nullptr;
        const auto len = env->GetArrayLength(input);
        std::vector<float> pcm(len);
        env->GetFloatArrayRegion(input, 0, len, pcm.data());
        if (env->ExceptionCheck()) return nullptr;
        auto params = whisper_full_default_params(WHISPER_SAMPLING_BEAM_SEARCH);
        params.n_threads = std::clamp(int(threads), 1, 4);
        params.language = "auto";
        params.token_timestamps = true;
        params.print_progress = params.print_realtime = params.print_timestamps = false;
        params.suppress_nst = true;
        params.abort_callback = [](void *ptr) { return static_cast<std::atomic_bool *>(ptr)->load(std::memory_order_relaxed); };
        params.abort_callback_user_data = cancel;
        if (whisper_full(ctx.get(), params, pcm.data(), len) != 0 || cancel->load(std::memory_order_relaxed)) return nullptr;
        std::ostringstream out;
        for (int line = 0; line < whisper_full_n_segments(ctx.get()); ++line) {
            const auto start = whisper_full_get_segment_t0(ctx.get(), line);
            const auto end = whisper_full_get_segment_t1(ctx.get(), line);
            for (int t = 0; t < whisper_full_n_tokens(ctx.get(), line); ++t) {
                auto token = whisper_full_get_token_data(ctx.get(), line, t);
                if (token.id >= whisper_token_eot(ctx.get())) continue;
                auto ts = token.t_dtw >= start && token.t_dtw <= end ? token.t_dtw : token.t0;
                const char *text = whisper_full_get_token_text(ctx.get(), line, t);
                if (text == nullptr || *text == '\0') continue;
                out << line << '\t' << start * 10 << '\t' << end * 10 << '\t'
                    << (ts >= start && ts <= end ? ts * 10 : -1) << '\t';
                for (auto p = reinterpret_cast<const unsigned char *>(text); *p; ++p) {
                    static const char hex[] = "0123456789abcdef";
                    out << hex[*p >> 4] << hex[*p & 15];
                }
                out << '\n';
            }
        }
        const auto result = out.str();
        auto array = env->NewByteArray(static_cast<jsize>(result.size()));
        if (array && !result.empty()) env->SetByteArrayRegion(array, 0, static_cast<jsize>(result.size()), reinterpret_cast<const jbyte *>(result.data()));
        return array;
    } catch (...) { return nullptr; }
}
