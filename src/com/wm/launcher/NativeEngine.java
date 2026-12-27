package com.wm.launcher;

public final class NativeEngine {
    private static boolean nativeLoaded = false;

    static {
        try {
            System.loadLibrary("wm_engine");
            nativeLoaded = true;
        } catch (Throwable ignored) {
            nativeLoaded = false;
        }
    }

    private static native void jniInit();
    private static native void jniSetPageTarget(float targetPage, float velocity);
    private static native void jniSetPageImmediate(float page);
    private static native void jniSetActionCenter(float target, boolean immediate);
    private static native void jniSetMaxScroll(float startMax, float appsMax);
    private static native void jniScrollBy(int page, float dy);
    private static native void jniFling(int page, float velocityY);
    private static native void jniStopFling(int page);
    private static native void jniScrollTo(int page, float y, boolean animate);
    private static native void jniSetTilt(float normX, float normY, boolean pressed);
    private static native int jniStep(float dt, float[] outState);
    private static native float jniSolveGrid(int[] tileSizes, int cols, float gridWidthPx, float gapPx, float[] outRects);
    private static native int jniFuzzyScore(String text, String query);

    private static float fPagePos, fPageTarget;
    private static float fStartY, fStartTarget, fStartVel, fStartMax;
    private static float fAppsY, fAppsTarget, fAppsVel, fAppsMax;
    private static float fActionPos, fActionTarget;
    private static boolean fStartFling, fAppsFling;

    public static void nativeInit() {
        if (nativeLoaded) {
            try { jniInit(); return; } catch (Throwable ignored) { nativeLoaded = false; }
        }
        fPagePos = fPageTarget = 0f;
        fStartY = fStartTarget = fStartVel = 0f;
        fAppsY = fAppsTarget = fAppsVel = 0f;
        fActionPos = fActionTarget = 0f;
        fStartFling = fAppsFling = false;
    }

    public static void nativeSetPageTarget(float targetPage, float velocity) {
        if (nativeLoaded) { jniSetPageTarget(targetPage, velocity); return; }
        fPageTarget = Math.max(0f, Math.min(1f, targetPage));
    }

    public static void nativeSetPageImmediate(float page) {
        if (nativeLoaded) { jniSetPageImmediate(page); return; }
        fPagePos = fPageTarget = Math.max(-0.15f, Math.min(1.15f, page));
    }

    public static void nativeSetActionCenter(float target, boolean immediate) {
        if (nativeLoaded) { jniSetActionCenter(target, immediate); return; }
        fActionTarget = Math.max(0f, Math.min(1f, target));
        if (immediate) fActionPos = fActionTarget;
    }

    public static void nativeSetMaxScroll(float startMax, float appsMax) {
        if (nativeLoaded) { jniSetMaxScroll(startMax, appsMax); return; }
        fStartMax = Math.max(0f, startMax);
        fAppsMax = Math.max(0f, appsMax);
    }

    public static void nativeScrollBy(int page, float dy) {
        if (nativeLoaded) { jniScrollBy(page, dy); return; }
        if (page == 0) { fStartFling = false; fStartY += dy; fStartTarget = Math.max(0f, Math.min(fStartMax, fStartY)); }
        else { fAppsFling = false; fAppsY += dy; fAppsTarget = Math.max(0f, Math.min(fAppsMax, fAppsY)); }
    }

    public static void nativeFling(int page, float velocityY) {
        if (nativeLoaded) { jniFling(page, velocityY); return; }
        if (page == 0) { fStartFling = true; fStartVel = velocityY; }
        else { fAppsFling = true; fAppsVel = velocityY; }
    }

    public static void nativeStopFling(int page) {
        if (nativeLoaded) { jniStopFling(page); return; }
        if (page == 0) { fStartFling = false; fStartVel = 0f; fStartTarget = Math.max(0f, Math.min(fStartMax, fStartY)); }
        else { fAppsFling = false; fAppsVel = 0f; fAppsTarget = Math.max(0f, Math.min(fAppsMax, fAppsY)); }
    }

    public static void nativeScrollTo(int page, float y, boolean animate) {
        if (nativeLoaded) { jniScrollTo(page, y, animate); return; }
        float c = Math.max(0f, Math.min(page == 0 ? fStartMax : fAppsMax, y));
        if (page == 0) { fStartFling = false; fStartTarget = c; if (!animate) fStartY = c; }
        else { fAppsFling = false; fAppsTarget = c; if (!animate) fAppsY = c; }
    }

    public static void nativeSetTilt(float normX, float normY, boolean pressed) {
        if (nativeLoaded) jniSetTilt(normX, normY, pressed);
    }

    public static int nativeStep(float dt, float[] outState) {
        if (nativeLoaded) return jniStep(dt, outState);
        fPagePos += (fPageTarget - fPagePos) * Math.min(1f, dt * 14f);
        fActionPos += (fActionTarget - fActionPos) * Math.min(1f, dt * 16f);
        if (fStartFling) {
            fStartY += fStartVel * dt; fStartVel *= (float) Math.exp(-3.4f * dt);
            if (Math.abs(fStartVel) < 25f) fStartFling = false;
            fStartTarget = Math.max(0f, Math.min(fStartMax, fStartY));
        } else fStartY += (fStartTarget - fStartY) * Math.min(1f, dt * 14f);
        if (fAppsFling) {
            fAppsY += fAppsVel * dt; fAppsVel *= (float) Math.exp(-3.2f * dt);
            if (Math.abs(fAppsVel) < 25f) fAppsFling = false;
            fAppsTarget = Math.max(0f, Math.min(fAppsMax, fAppsY));
        } else fAppsY += (fAppsTarget - fAppsY) * Math.min(1f, dt * 14f);
        outState[0] = fPagePos; outState[1] = fStartY; outState[2] = fAppsY;
        outState[3] = 0f; outState[4] = 0f; outState[5] = 1f; outState[6] = fActionPos;
        return 1;
    }

    public static float nativeSolveGrid(int[] tileSizes, int cols, float gridWidthPx, float gapPx, float[] outRects) {
        if (nativeLoaded) return jniSolveGrid(tileSizes, cols, gridWidthPx, gapPx, outRects);
        float unit = Math.max(10f, (gridWidthPx - gapPx * (cols - 1)) / cols);
        boolean[][] occ = new boolean[128][cols];
        int maxRow = 0;
        for (int i = 0; i < tileSizes.length; i++) {
            int st = tileSizes[i];
            int cw = st == 1 ? 1 : (st == 2 ? 2 : Math.min(cols, 4));
            int ch = st == 1 ? 1 : (st == 4 ? Math.min(cols, 4) : 2);
            int pr = 0, pc = 0;
            outer: for (int r = 0; r < 120; r++) {
                for (int c = 0; c <= cols - cw; c++) {
                    boolean ok = true;
                    for (int dr = 0; dr < ch && ok; dr++)
                        for (int dc = 0; dc < cw; dc++)
                            if (occ[r + dr][c + dc]) { ok = false; break; }
                    if (ok) { pr = r; pc = c; break outer; }
                }
            }
            for (int dr = 0; dr < ch; dr++)
                for (int dc = 0; dc < cw; dc++) occ[pr + dr][pc + dc] = true;
            if (pr + ch > maxRow) maxRow = pr + ch;
            outRects[i * 4 + 0] = pc * (unit + gapPx);
            outRects[i * 4 + 1] = pr * (unit + gapPx);
            outRects[i * 4 + 2] = cw * unit + (cw - 1) * gapPx;
            outRects[i * 4 + 3] = ch * unit + (ch - 1) * gapPx;
        }
        return maxRow == 0 ? 0f : maxRow * unit + (maxRow - 1) * gapPx;
    }

    public static int nativeFuzzyScore(String text, String query) {
        if (nativeLoaded) return jniFuzzyScore(text, query);
        if (query == null || query.isEmpty()) return 100;
        String t = text.toLowerCase(), q = query.toLowerCase();
        int idx = t.indexOf(q);
        return idx >= 0 ? (1000 - idx) : -1;
    }
}
