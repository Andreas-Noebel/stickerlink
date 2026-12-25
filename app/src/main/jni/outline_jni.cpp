// Draws an outline around the content of a bitmap, for the Kotlin class StickerRenderer.

#include <jni.h>
#include <android/bitmap.h>
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <vector>

extern "C" JNIEXPORT jboolean JNICALL
Java_de_andreasnoebel_stickerlink_libwebp_StickerRenderer_nativeDrawOutline(
        JNIEnv *env, jobject, jobject bitmap, jint outlineWidth, jint red, jint green, jint blue) {
    AndroidBitmapInfo info;
    void *address;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS
        || info.format != ANDROID_BITMAP_FORMAT_RGBA_8888
        || AndroidBitmap_lockPixels(env, bitmap, &address) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return JNI_FALSE;
    }
    const int width = static_cast<int>(info.width), height = static_cast<int>(info.height);
    const auto row = [&](int y) { return static_cast<uint8_t *>(address) + y * info.stride; };

    // Distance to the closest visible pixel in the same column. Larger distances don't matter.
    const int range = outlineWidth + 1;
    std::vector<int> distances(static_cast<size_t>(width) * height);
    for (int y = 0; y < height; ++y) {
        const uint8_t *pixels = row(y);
        int *current = &distances[static_cast<size_t>(y) * width];
        for (int x = 0; x < width; ++x) {
            const int above = y > 0 ? current[x - width] : range;
            current[x] = pixels[x * 4 + 3] >= 128 ? 0 : std::min(above + 1, range);
        }
    }
    for (int y = height - 2; y >= 0; --y) {
        int *current = &distances[static_cast<size_t>(y) * width];
        for (int x = 0; x < width; ++x) {
            current[x] = std::min(current[x], current[x + width] + 1);
        }
    }

    // Combined with the distance within the row, this is the real distance
    std::vector<int> squares(width);
    for (int y = 0; y < height; ++y) {
        const int *current = &distances[static_cast<size_t>(y) * width];
        if (std::all_of(current, current + width, [&](int d) { return d >= range; })) continue;
        std::fill(squares.begin(), squares.end(), range * range);
        for (int shift = -outlineWidth; shift <= outlineWidth; ++shift) {
            const int start = std::max(0, -shift), end = std::min(width, width - shift);
            for (int x = start; x < end; ++x) {
                const int distance = current[x + shift];
                squares[x] = std::min(squares[x], distance * distance + shift * shift);
            }
        }

        uint8_t *pixels = row(y);
        for (int x = 0; x < width; ++x) {
            uint8_t *pixel = pixels + x * 4;
            if (pixel[3] == 255 || squares[x] >= range * range) continue;
            // The colors of a bitmap are already multiplied with their opacity
            const float distance = std::sqrt(static_cast<float>(squares[x]));
            const float coverage = std::clamp(outlineWidth + 0.5f - distance, 0.0f, 1.0f)
                                   * (255 - pixel[3]) / 255.0f;
            const int colors[4] = {red, green, blue, 255};
            for (int i = 0; i < 4; ++i) {
                pixel[i] = static_cast<uint8_t>(
                        std::min(255.0f, pixel[i] + colors[i] * coverage + 0.5f));
            }
        }
    }
    AndroidBitmap_unlockPixels(env, bitmap);
    return JNI_TRUE;
}
