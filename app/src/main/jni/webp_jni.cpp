// Connects the Kotlin classes WebPDecoder and WebPEncoder with the animation functions of libwebp.

#include <jni.h>
#include <android/bitmap.h>
#include <algorithm>
#include <cstdint>
#include <cstring>
#include <memory>
#include <vector>
#include "webp/decode.h"
#include "webp/demux.h"
#include "webp/encode.h"
#include "webp/mux.h"

namespace {

// Several images of this size are held in memory, so this protects against crashes
constexpr int64_t MAX_PIXELS = 8000000;

void throwIOException(JNIEnv *env, const char *message) {
    env->ThrowNew(env->FindClass("java/io/IOException"), message);
}

/** Gives access to the pixels of a bitmap with 8 bits per channel. */
class LockedBitmap {
public:
    LockedBitmap(JNIEnv *env, jobject bitmap, uint32_t width, uint32_t height)
            : env(env), bitmap(bitmap) {
        AndroidBitmapInfo info;
        if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS
            || info.format != ANDROID_BITMAP_FORMAT_RGBA_8888
            || info.width != width || info.height != height
            || AndroidBitmap_lockPixels(env, bitmap, &address) != ANDROID_BITMAP_RESULT_SUCCESS) {
            address = nullptr;
            throwIOException(env, "Bitmap has the wrong size or format");
            return;
        }
        stride = info.stride;
    }

    ~LockedBitmap() {
        if (address != nullptr) AndroidBitmap_unlockPixels(env, bitmap);
    }

    LockedBitmap(const LockedBitmap &) = delete;

    bool isValid() const { return address != nullptr; }

    uint8_t *row(uint32_t y) const { return static_cast<uint8_t *>(address) + y * stride; }

private:
    JNIEnv *env;
    jobject bitmap;
    void *address = nullptr;
    uint32_t stride = 0;
};

struct Decoder {
    std::vector<uint8_t> data; // Has to exist as long as the decoder
    WebPAnimDecoder *decoder = nullptr;
    WebPAnimInfo info = {};

    ~Decoder() { WebPAnimDecoderDelete(decoder); }
};

Decoder *toDecoder(jlong handle) { return reinterpret_cast<Decoder *>(handle); }

/** Android multiplies the colors of a bitmap with their opacity, but WebP does not. */
uint32_t toArgb(const uint8_t *rgba) {
    const uint32_t alpha = rgba[3];
    if (alpha == 0) return 0;
    uint32_t red = rgba[0], green = rgba[1], blue = rgba[2];
    if (alpha != 255) {
        red = std::min(255u, (red * 255 + alpha / 2) / alpha);
        green = std::min(255u, (green * 255 + alpha / 2) / alpha);
        blue = std::min(255u, (blue * 255 + alpha / 2) / alpha);
    }
    return alpha << 24 | red << 16 | green << 8 | blue;
}

/** Copies an area of the bitmap to the picture, which has the size of the area. */
bool copyArea(JNIEnv *env, jobject bitmap, int left, int top, WebPPicture *picture) {
    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return false;
    if (left < 0 || top < 0 || left + picture->width > static_cast<int64_t>(info.width)
        || top + picture->height > static_cast<int64_t>(info.height)) {
        throwIOException(env, "Area is outside of the bitmap");
        return false;
    }
    const LockedBitmap source(env, bitmap, info.width, info.height);
    if (!source.isValid()) return false;
    for (int y = 0; y < picture->height; ++y) {
        const uint8_t *from = source.row(top + y) + left * 4;
        uint32_t *to = picture->argb + static_cast<ptrdiff_t>(y) * picture->argb_stride;
        for (int x = 0; x < picture->width; ++x) to[x] = toArgb(from + x * 4);
    }
    return true;
}

jbyteArray toByteArray(JNIEnv *env, const uint8_t *bytes, size_t size) {
    jbyteArray result = env->NewByteArray(static_cast<jsize>(size));
    if (result != nullptr) {
        env->SetByteArrayRegion(result, 0, static_cast<jsize>(size),
                                reinterpret_cast<const jbyte *>(bytes));
    }
    return result;
}

std::vector<jint> toVector(JNIEnv *env, jintArray array) {
    std::vector<jint> result(env->GetArrayLength(array));
    env->GetIntArrayRegion(array, 0, static_cast<jsize>(result.size()), result.data());
    return result;
}

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_de_andreasnoebel_stickerlink_libwebp_WebPDecoder_nativeCreate(
        JNIEnv *env, jobject, jbyteArray data) {
    auto decoder = std::make_unique<Decoder>();
    decoder->data.resize(env->GetArrayLength(data));
    env->GetByteArrayRegion(data, 0, static_cast<jsize>(decoder->data.size()),
                            reinterpret_cast<jbyte *>(decoder->data.data()));

    WebPAnimDecoderOptions options;
    WebPBitstreamFeatures features;
    if (WebPGetFeatures(decoder->data.data(), decoder->data.size(), &features) == VP8_STATUS_OK
        && static_cast<int64_t>(features.width) * features.height <= MAX_PIXELS
        && WebPAnimDecoderOptionsInit(&options)) {
        options.color_mode = MODE_rgbA;
        options.use_threads = 1;
        const WebPData webpData = {decoder->data.data(), decoder->data.size()};
        decoder->decoder = WebPAnimDecoderNew(&webpData, &options);
    }
    if (decoder->decoder == nullptr
        || !WebPAnimDecoderGetInfo(decoder->decoder, &decoder->info)) {
        throwIOException(env, "WebP file is damaged, incomplete or too large");
        return 0;
    }
    return reinterpret_cast<jlong>(decoder.release());
}

extern "C" JNIEXPORT jint JNICALL
Java_de_andreasnoebel_stickerlink_libwebp_WebPDecoder_nativeGetWidth(
        JNIEnv *, jobject, jlong handle) {
    return static_cast<jint>(toDecoder(handle)->info.canvas_width);
}

extern "C" JNIEXPORT jint JNICALL
Java_de_andreasnoebel_stickerlink_libwebp_WebPDecoder_nativeGetHeight(
        JNIEnv *, jobject, jlong handle) {
    return static_cast<jint>(toDecoder(handle)->info.canvas_height);
}

extern "C" JNIEXPORT jintArray JNICALL
Java_de_andreasnoebel_stickerlink_libwebp_WebPDecoder_nativeGetDurations(
        JNIEnv *env, jobject, jlong handle) {
    std::vector<jint> durations;
    WebPIterator iterator;
    if (WebPDemuxGetFrame(WebPAnimDecoderGetDemuxer(toDecoder(handle)->decoder), 1, &iterator)) {
        do {
            durations.push_back(iterator.duration);
        } while (WebPDemuxNextFrame(&iterator));
        WebPDemuxReleaseIterator(&iterator);
    }
    jintArray result = env->NewIntArray(static_cast<jsize>(durations.size()));
    if (result != nullptr) {
        env->SetIntArrayRegion(result, 0, static_cast<jsize>(durations.size()), durations.data());
    }
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_de_andreasnoebel_stickerlink_libwebp_WebPDecoder_nativeReset(
        JNIEnv *, jobject, jlong handle) {
    WebPAnimDecoderReset(toDecoder(handle)->decoder);
}

extern "C" JNIEXPORT void JNICALL
Java_de_andreasnoebel_stickerlink_libwebp_WebPDecoder_nativeDecodeNext(
        JNIEnv *env, jobject, jlong handle, jobject bitmap) {
    Decoder *decoder = toDecoder(handle);
    uint8_t *pixels;
    int timestamp;
    if (!WebPAnimDecoderGetNext(decoder->decoder, &pixels, &timestamp)) {
        throwIOException(env, "Frame of WebP file is damaged");
        return;
    }
    const uint32_t width = decoder->info.canvas_width;
    const uint32_t height = decoder->info.canvas_height;
    const LockedBitmap target(env, bitmap, width, height);
    if (!target.isValid()) return;
    for (uint32_t y = 0; y < height; ++y) {
        memcpy(target.row(y), pixels + static_cast<size_t>(y) * width * 4, width * 4);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_de_andreasnoebel_stickerlink_libwebp_WebPDecoder_nativeDelete(
        JNIEnv *, jobject, jlong handle) {
    delete toDecoder(handle);
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_de_andreasnoebel_stickerlink_libwebp_WebPEncoder_nativeEncode(
        JNIEnv *env, jobject, jobject bitmap, jint left, jint top, jint width, jint height,
        jint quality) {
    WebPConfig config;
    WebPPicture picture;
    if (!WebPConfigPreset(&config, WEBP_PRESET_DEFAULT, static_cast<float>(quality))
        || !WebPPictureInit(&picture)) {
        throwIOException(env, "WebP encoder could not be initialized");
        return nullptr;
    }
    // Slightly faster than the default of 4 with almost the same result
    config.method = 3;
    picture.use_argb = 1;
    picture.width = width;
    picture.height = height;
    WebPMemoryWriter writer;
    WebPMemoryWriterInit(&writer);
    picture.writer = WebPMemoryWrite;
    picture.custom_ptr = &writer;

    jbyteArray result = nullptr;
    if (!WebPPictureAlloc(&picture)) {
        throwIOException(env, "Image is too large");
    } else if (copyArea(env, bitmap, left, top, &picture)) {
        if (WebPEncode(&config, &picture)) {
            result = toByteArray(env, writer.mem, writer.size);
        } else {
            throwIOException(env, "Image could not be compressed");
        }
    }
    WebPMemoryWriterClear(&writer);
    WebPPictureFree(&picture);
    return result;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_de_andreasnoebel_stickerlink_libwebp_WebPEncoder_nativeAssemble(
        JNIEnv *env, jobject, jint width, jint height, jobjectArray images,
        jintArray lefts, jintArray tops, jintArray durations) {
    const auto x = toVector(env, lefts), y = toVector(env, tops), time = toVector(env, durations);

    WebPMux *mux = WebPMuxNew();
    const WebPMuxAnimParams params = {0, 0}; // Transparent background, endless repetition
    bool ok = WebPMuxSetCanvasSize(mux, width, height) == WEBP_MUX_OK
              && WebPMuxSetAnimationParams(mux, &params) == WEBP_MUX_OK;
    for (jsize i = 0; ok && i < static_cast<jsize>(time.size()); ++i) {
        auto image = static_cast<jbyteArray>(env->GetObjectArrayElement(images, i));
        jbyte *bytes = env->GetByteArrayElements(image, nullptr);
        if (bytes == nullptr) { // Out of memory, the exception has already been thrown
            WebPMuxDelete(mux);
            return nullptr;
        }
        WebPMuxFrameInfo frame = {};
        frame.id = WEBP_CHUNK_ANMF;
        frame.bitstream.bytes = reinterpret_cast<uint8_t *>(bytes);
        frame.bitstream.size = env->GetArrayLength(image);
        frame.x_offset = x[i];
        frame.y_offset = y[i];
        frame.duration = time[i];
        frame.dispose_method = WEBP_MUX_DISPOSE_NONE;
        frame.blend_method = WEBP_MUX_NO_BLEND;
        ok = WebPMuxPushFrame(mux, &frame, 1) == WEBP_MUX_OK;
        env->ReleaseByteArrayElements(image, bytes, JNI_ABORT);
        env->DeleteLocalRef(image);
    }

    WebPData data;
    WebPDataInit(&data);
    ok = ok && WebPMuxAssemble(mux, &data) == WEBP_MUX_OK;
    WebPMuxDelete(mux);
    jbyteArray result = nullptr;
    if (ok) {
        result = toByteArray(env, data.bytes, data.size);
    } else {
        throwIOException(env, "WebP animation could not be created");
    }
    WebPDataClear(&data);
    return result;
}
