// Connects the Kotlin class OpusEncoder with the encoder of libopus.

#include <jni.h>
#include <algorithm>
#include <memory>
#include <vector>
#include "opus.h"

namespace {

constexpr int SAMPLE_RATE = 48000;
constexpr int FRAME_SIZE = 960; // 20 ms
constexpr int MAX_PACKET_SIZE = 1275;

using Encoder = std::unique_ptr<OpusEncoder, decltype(&opus_encoder_destroy)>;

void throwIOException(JNIEnv *env, const char *message) {
    env->ThrowNew(env->FindClass("java/io/IOException"), message);
}

/** Returns an empty pointer and throws an exception if it fails. */
Encoder createEncoder(JNIEnv *env) {
    int error = OPUS_OK;
    Encoder encoder(opus_encoder_create(SAMPLE_RATE, 1, OPUS_APPLICATION_AUDIO, &error),
                    opus_encoder_destroy);
    if (error != OPUS_OK) {
        encoder.reset();
        throwIOException(env, "Encoder could not be created");
    }
    return encoder;
}

}

extern "C" JNIEXPORT jint JNICALL
Java_de_andreasnoebel_stickerlink_sound_OpusEncoder_nativeGetDelay(JNIEnv *env, jobject) {
    const Encoder encoder = createEncoder(env);
    opus_int32 delay = 0;
    if (encoder) opus_encoder_ctl(encoder.get(), OPUS_GET_LOOKAHEAD(&delay));
    return delay;
}

extern "C" JNIEXPORT jobjectArray JNICALL
Java_de_andreasnoebel_stickerlink_sound_OpusEncoder_nativeEncode(
        JNIEnv *env, jobject, jfloatArray samples, jint bitrate) {
    const Encoder encoder = createEncoder(env);
    if (!encoder) return nullptr;
    opus_int32 delay = 0;
    if (opus_encoder_ctl(encoder.get(), OPUS_SET_BITRATE(bitrate)) != OPUS_OK
        || opus_encoder_ctl(encoder.get(), OPUS_GET_LOOKAHEAD(&delay)) != OPUS_OK) {
        throwIOException(env, "Encoder does not accept the settings");
        return nullptr;
    }

    // The end of the sound comes out of the decoder later, so silence has to follow
    const jsize length = env->GetArrayLength(samples);
    const jsize frames = (length + delay + FRAME_SIZE - 1) / FRAME_SIZE;
    const jobjectArray packets =
            env->NewObjectArray(frames, env->FindClass("[B"), nullptr);
    if (packets == nullptr) return nullptr;

    std::vector<float> input(FRAME_SIZE);
    std::vector<unsigned char> output(MAX_PACKET_SIZE);
    for (jsize frame = 0; frame < frames; ++frame) {
        const jsize start = frame * FRAME_SIZE;
        const jsize count = std::clamp(length - start, 0, FRAME_SIZE);
        if (count > 0) env->GetFloatArrayRegion(samples, start, count, input.data());
        std::fill(input.begin() + count, input.end(), 0.0f);

        const int size = opus_encode_float(
                encoder.get(), input.data(), FRAME_SIZE, output.data(), MAX_PACKET_SIZE);
        if (size < 0) {
            throwIOException(env, opus_strerror(size));
            return nullptr;
        }
        const jbyteArray packet = env->NewByteArray(size);
        if (packet == nullptr) return nullptr;
        env->SetByteArrayRegion(packet, 0, size, reinterpret_cast<jbyte *>(output.data()));
        env->SetObjectArrayElement(packets, frame, packet);
        env->DeleteLocalRef(packet);
    }
    return packets;
}
