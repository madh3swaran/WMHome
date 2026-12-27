#include <jni.h>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <vector>
#include <string>
#include <algorithm>
#include <cctype>

namespace {

struct SpringState {
    float pos = 0.0f;
    float vel = 0.0f;
    float target = 0.0f;
};

inline void stepSpring(SpringState& s, float stiffness, float damping, float dt) {
    if (dt <= 0.0f) return;
    if (dt > 0.05f) dt = 0.05f;
    const int substeps = 2;
    const float h = dt / substeps;
    for (int i = 0; i < substeps; ++i) {
        float force = (s.target - s.pos) * stiffness;
        float damp = -s.vel * damping;
        s.vel += (force + damp) * h;
        s.pos += s.vel * h;
    }
    if (std::fabs(s.target - s.pos) < 0.05f && std::fabs(s.vel) < 0.5f) {
        s.pos = s.target;
        s.vel = 0.0f;
    }
}

struct W10MEngine {
    SpringState pageX;        // 0 = Start, 1 = All Apps
    SpringState startScrollY;
    SpringState appsScrollY;
    SpringState tiltX;
    SpringState tiltY;
    SpringState tiltScale;
    SpringState actionCenter; // 0 = closed, 1 = open
    float startMaxScroll = 0.0f;
    float appsMaxScroll = 0.0f;
    float startVelocity = 0.0f;
    float appsVelocity = 0.0f;
    bool startFlinging = false;
    bool appsFlinging = false;
};

static W10MEngine g_w10;

} // namespace

extern "C" {

JNIEXPORT void JNICALL
Java_com_wm_launcher_NativeEngine_jniInit(JNIEnv*, jclass) {
    g_w10 = W10MEngine{};
    g_w10.tiltScale.pos = 1.0f;
    g_w10.tiltScale.target = 1.0f;
}

JNIEXPORT void JNICALL
Java_com_wm_launcher_NativeEngine_jniSetPageTarget(JNIEnv*, jclass, jfloat targetPage, jfloat velocity) {
    g_w10.pageX.target = std::max(0.0f, std::min(1.0f, targetPage));
    g_w10.pageX.vel += velocity * 0.0005f;
}

JNIEXPORT void JNICALL
Java_com_wm_launcher_NativeEngine_jniSetPageImmediate(JNIEnv*, jclass, jfloat page) {
    float p = std::max(-0.15f, std::min(1.15f, page));
    g_w10.pageX.pos = p;
    g_w10.pageX.target = p;
    g_w10.pageX.vel = 0.0f;
}

JNIEXPORT void JNICALL
Java_com_wm_launcher_NativeEngine_jniSetActionCenter(JNIEnv*, jclass, jfloat target, jboolean immediate) {
    float t = std::max(0.0f, std::min(1.0f, target));
    g_w10.actionCenter.target = t;
    if (immediate) {
        g_w10.actionCenter.pos = t;
        g_w10.actionCenter.vel = 0.0f;
    }
}

JNIEXPORT void JNICALL
Java_com_wm_launcher_NativeEngine_jniSetMaxScroll(JNIEnv*, jclass, jfloat startMax, jfloat appsMax) {
    g_w10.startMaxScroll = std::max(0.0f, startMax);
    g_w10.appsMaxScroll = std::max(0.0f, appsMax);
    if (g_w10.startScrollY.target > g_w10.startMaxScroll) g_w10.startScrollY.target = g_w10.startMaxScroll;
    if (g_w10.appsScrollY.target > g_w10.appsMaxScroll) g_w10.appsScrollY.target = g_w10.appsMaxScroll;
}

JNIEXPORT void JNICALL
Java_com_wm_launcher_NativeEngine_jniScrollBy(JNIEnv*, jclass, jint page, jfloat dy) {
    if (page == 0) {
        g_w10.startFlinging = false;
        float next = g_w10.startScrollY.pos + dy;
        if (next < 0.0f || next > g_w10.startMaxScroll) next = g_w10.startScrollY.pos + dy * 0.32f;
        g_w10.startScrollY.pos = next;
        g_w10.startScrollY.target = std::max(0.0f, std::min(g_w10.startMaxScroll, next));
        g_w10.startScrollY.vel = 0.0f;
    } else {
        g_w10.appsFlinging = false;
        float next = g_w10.appsScrollY.pos + dy;
        if (next < 0.0f || next > g_w10.appsMaxScroll) next = g_w10.appsScrollY.pos + dy * 0.32f;
        g_w10.appsScrollY.pos = next;
        g_w10.appsScrollY.target = std::max(0.0f, std::min(g_w10.appsMaxScroll, next));
        g_w10.appsScrollY.vel = 0.0f;
    }
}

JNIEXPORT void JNICALL
Java_com_wm_launcher_NativeEngine_jniFling(JNIEnv*, jclass, jint page, jfloat velocityY) {
    if (page == 0) {
        g_w10.startFlinging = true;
        g_w10.startVelocity = velocityY;
    } else {
        g_w10.appsFlinging = true;
        g_w10.appsVelocity = velocityY;
    }
}

JNIEXPORT void JNICALL
Java_com_wm_launcher_NativeEngine_jniStopFling(JNIEnv*, jclass, jint page) {
    if (page == 0) {
        g_w10.startFlinging = false;
        g_w10.startVelocity = 0.0f;
        g_w10.startScrollY.target = std::max(0.0f, std::min(g_w10.startMaxScroll, g_w10.startScrollY.pos));
    } else {
        g_w10.appsFlinging = false;
        g_w10.appsVelocity = 0.0f;
        g_w10.appsScrollY.target = std::max(0.0f, std::min(g_w10.appsMaxScroll, g_w10.appsScrollY.pos));
    }
}

JNIEXPORT void JNICALL
Java_com_wm_launcher_NativeEngine_jniScrollTo(JNIEnv*, jclass, jint page, jfloat y, jboolean animate) {
    float clamped = std::max(0.0f, std::min(page == 0 ? g_w10.startMaxScroll : g_w10.appsMaxScroll, y));
    if (page == 0) {
        g_w10.startFlinging = false;
        g_w10.startScrollY.target = clamped;
        if (!animate) { g_w10.startScrollY.pos = clamped; g_w10.startScrollY.vel = 0.0f; }
    } else {
        g_w10.appsFlinging = false;
        g_w10.appsScrollY.target = clamped;
        if (!animate) { g_w10.appsScrollY.pos = clamped; g_w10.appsScrollY.vel = 0.0f; }
    }
}

JNIEXPORT void JNICALL
Java_com_wm_launcher_NativeEngine_jniSetTilt(JNIEnv*, jclass, jfloat normX, jfloat normY, jboolean pressed) {
    if (pressed) {
        g_w10.tiltX.target = normY * -7.5f;
        g_w10.tiltY.target = normX * 7.5f;
        g_w10.tiltScale.target = 0.968f;
    } else {
        g_w10.tiltX.target = 0.0f;
        g_w10.tiltY.target = 0.0f;
        g_w10.tiltScale.target = 1.0f;
    }
}

// Writes 7 floats: [0]=pageX, [1]=startScrollY, [2]=appsScrollY, [3]=tiltX, [4]=tiltY, [5]=tiltScale, [6]=actionCenter
JNIEXPORT jint JNICALL
Java_com_wm_launcher_NativeEngine_jniStep(JNIEnv* env, jclass, jfloat dt, jfloatArray outState) {
    stepSpring(g_w10.pageX, 250.0f, 29.0f, dt);
    stepSpring(g_w10.actionCenter, 270.0f, 30.0f, dt);

    if (g_w10.startFlinging) {
        g_w10.startScrollY.pos += g_w10.startVelocity * dt;
        g_w10.startVelocity *= std::exp(-3.4f * dt);
        if (g_w10.startScrollY.pos < 0.0f || g_w10.startScrollY.pos > g_w10.startMaxScroll) {
            g_w10.startVelocity *= std::exp(-14.0f * dt);
            g_w10.startScrollY.target = std::max(0.0f, std::min(g_w10.startMaxScroll, g_w10.startScrollY.pos));
            if (std::fabs(g_w10.startVelocity) < 80.0f) g_w10.startFlinging = false;
        } else {
            g_w10.startScrollY.target = g_w10.startScrollY.pos;
            if (std::fabs(g_w10.startVelocity) < 25.0f) { g_w10.startFlinging = false; g_w10.startVelocity = 0.0f; }
        }
    } else {
        stepSpring(g_w10.startScrollY, 220.0f, 27.0f, dt);
    }

    if (g_w10.appsFlinging) {
        g_w10.appsScrollY.pos += g_w10.appsVelocity * dt;
        g_w10.appsVelocity *= std::exp(-3.2f * dt);
        if (g_w10.appsScrollY.pos < 0.0f || g_w10.appsScrollY.pos > g_w10.appsMaxScroll) {
            g_w10.appsVelocity *= std::exp(-14.0f * dt);
            g_w10.appsScrollY.target = std::max(0.0f, std::min(g_w10.appsMaxScroll, g_w10.appsScrollY.pos));
            if (std::fabs(g_w10.appsVelocity) < 80.0f) g_w10.appsFlinging = false;
        } else {
            g_w10.appsScrollY.target = g_w10.appsScrollY.pos;
            if (std::fabs(g_w10.appsVelocity) < 25.0f) { g_w10.appsFlinging = false; g_w10.appsVelocity = 0.0f; }
        }
    } else {
        stepSpring(g_w10.appsScrollY, 220.0f, 27.0f, dt);
    }

    stepSpring(g_w10.tiltX, 340.0f, 30.0f, dt);
    stepSpring(g_w10.tiltY, 340.0f, 30.0f, dt);
    stepSpring(g_w10.tiltScale, 380.0f, 32.0f, dt);

    float buf[7] = {
        g_w10.pageX.pos,
        g_w10.startScrollY.pos,
        g_w10.appsScrollY.pos,
        g_w10.tiltX.pos,
        g_w10.tiltY.pos,
        g_w10.tiltScale.pos,
        g_w10.actionCenter.pos
    };
    env->SetFloatArrayRegion(outState, 0, 7, buf);

    bool active = g_w10.startFlinging || g_w10.appsFlinging ||
                  g_w10.pageX.pos != g_w10.pageX.target ||
                  g_w10.actionCenter.pos != g_w10.actionCenter.target ||
                  g_w10.startScrollY.pos != g_w10.startScrollY.target ||
                  g_w10.appsScrollY.pos != g_w10.appsScrollY.target ||
                  g_w10.tiltX.pos != g_w10.tiltX.target ||
                  g_w10.tiltY.pos != g_w10.tiltY.target ||
                  g_w10.tiltScale.pos != g_w10.tiltScale.target;
    return active ? 1 : 0;
}

JNIEXPORT jfloat JNICALL
Java_com_wm_launcher_NativeEngine_jniSolveGrid(
        JNIEnv* env, jclass,
        jintArray tileSizes, jint cols, jfloat gridWidthPx, jfloat gapPx, jfloatArray outRects) {
    jsize count = env->GetArrayLength(tileSizes);
    jint* sizes = env->GetIntArrayElements(tileSizes, nullptr);
    float unit = (gridWidthPx - gapPx * (cols - 1)) / static_cast<float>(cols);
    if (unit < 10.0f) unit = 10.0f;

    std::vector<uint32_t> occ(256, 0);
    std::vector<float> rects(count * 4, 0.0f);
    int maxRowUsed = 0;

    for (jsize i = 0; i < count; ++i) {
        int st = sizes[i];
        int cw = 2, ch = 2;
        if (st == 1) { cw = 1; ch = 1; }
        else if (st == 2) { cw = 2; ch = 2; }
        else if (st == 3) { cw = std::min(cols, 4); ch = 2; } // Wide 4x2
        else if (st == 4) { cw = std::min(cols, 4); ch = 4; } // W10M Large 4x4

        if (cw > cols) cw = cols;
        int placedRow = 0, placedCol = 0;
        bool found = false;
        for (int r = 0; !found; ++r) {
            if (r + ch + 8 >= static_cast<int>(occ.size())) occ.resize(r + 64, 0);
            for (int c = 0; c <= cols - cw; ++c) {
                bool ok = true;
                for (int dr = 0; dr < ch && ok; ++dr) {
                    for (int dc = 0; dc < cw; ++dc) {
                        if (occ[r + dr] & (1u << (c + dc))) { ok = false; break; }
                    }
                }
                if (ok) { placedRow = r; placedCol = c; found = true; break; }
            }
        }
        for (int dr = 0; dr < ch; ++dr)
            for (int dc = 0; dc < cw; ++dc)
                occ[placedRow + dr] |= (1u << (placedCol + dc));
        if (placedRow + ch > maxRowUsed) maxRowUsed = placedRow + ch;

        rects[i * 4 + 0] = placedCol * (unit + gapPx);
        rects[i * 4 + 1] = placedRow * (unit + gapPx);
        rects[i * 4 + 2] = cw * unit + (cw - 1) * gapPx;
        rects[i * 4 + 3] = ch * unit + (ch - 1) * gapPx;
    }

    env->ReleaseIntArrayElements(tileSizes, sizes, JNI_ABORT);
    env->SetFloatArrayRegion(outRects, 0, count * 4, rects.data());
    if (maxRowUsed == 0) return 0.0f;
    return maxRowUsed * unit + (maxRowUsed - 1) * gapPx;
}

JNIEXPORT jint JNICALL
Java_com_wm_launcher_NativeEngine_jniFuzzyScore(JNIEnv* env, jclass, jstring jText, jstring jQuery) {
    if (!jText || !jQuery) return 0;
    const char* text = env->GetStringUTFChars(jText, nullptr);
    const char* query = env->GetStringUTFChars(jQuery, nullptr);
    size_t qLen = std::strlen(query);
    if (qLen == 0) {
        env->ReleaseStringUTFChars(jText, text);
        env->ReleaseStringUTFChars(jQuery, query);
        return 100;
    }
    std::string tStr(text), qStr(query);
    for (char& c : tStr) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    for (char& c : qStr) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));

    int score = -1;
    size_t pos = tStr.find(qStr);
    if (pos == 0) score = 1000 - static_cast<int>(tStr.size());
    else if (pos != std::string::npos) score = 500 - static_cast<int>(pos);
    else {
        size_t qi = 0;
        for (size_t ti = 0; ti < tStr.size() && qi < qStr.size(); ++ti) {
            if (tStr[ti] == qStr[qi]) ++qi;
        }
        if (qi == qStr.size()) score = 150;
    }
    env->ReleaseStringUTFChars(jText, text);
    env->ReleaseStringUTFChars(jQuery, query);
    return score;
}

} // extern "C"
