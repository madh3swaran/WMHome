package com.wm.launcher;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Camera;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.hardware.camera2.CameraManager;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Choreographer;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class WMCanvasView extends View implements Choreographer.FrameCallback {
    public interface HostCallback {
        void onOpenSettings();
        void onRequestSearchInput(boolean cortanaMode);
        void onPageProgress(float pageX);
    }

    private final HostCallback callback;
    private WMTheme theme;
    private List<AppItem> allApps = new ArrayList<>();
    private List<AppItem> filteredApps = new ArrayList<>();
    private List<TileItem> tiles = new ArrayList<>();

    private final float density;
    private final int touchSlop;
    private float startContentHeight = 0f;
    private float appsContentHeight = 0f;

    private final float[] phys = new float[7];
    private long lastFrameNs = 0L;
    private boolean frameScheduled = false;

    private VelocityTracker velocityTracker;
    private float downX, downY, lastX, lastY;
    private int dragMode = 0; // 0=none, 1=horiz, 2=vert, 3=reorder, 4=actionCenterDrag
    private int pressedTileIdx = -1;
    private int pressedAppIdx = -1;
    private float appPressScale = 1.0f;
    private boolean longPressFired = false;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable longPressRunnable;

    private boolean editMode = false;
    private int selectedEditTileIdx = -1;
    private final RectF unpinBtnRect = new RectF();
    private final RectF resizeBtnRect = new RectF();

    private boolean jumpListOpen = false;
    private final Map<Character, Float> sectionOffsets = new HashMap<>();
    private final List<Object> appRows = new ArrayList<>();
    private final List<Float> appRowY = new ArrayList<>();

    private String searchQuery = "";
    private final RectF searchBoxRect = new RectF();
    private final RectF settingsBtnRect = new RectF();
    private final RectF backToStartRect = new RectF();
    private final RectF arrowToAppsRect = new RectF();

    private final RectF cortanaBarRect = new RectF();
    private final RectF allAppsPillRect = new RectF();
    private final RectF actionTriggerRect = new RectF();
    private final RectF[] acTileRects = new RectF[8];
    private final RectF acCollapseRect = new RectF();
    private boolean actionCenterOpen = false;

    // Gestures Ball (floating quick widgets & settings hub)
    private float ballX = -1f, ballY = -1f;
    private boolean ballDragging = false;
    private boolean ballMenuOpen = false;
    private final RectF[] ballWidgetRects = new RectF[8];

    private boolean torchOn = false;
    private String torchCamId = null;
    private int batteryPct = 100;
    private boolean batteryCharging = false;
    private boolean wifiConnected = false;
    private Bitmap wallpaperBitmap = null;
    private Bitmap scaledWallpaper = null;
    private Shader cachedGradient = null;
    private int cachedGradMode = -1, cachedGradW = 0, cachedGradH = 0;
    private final PorterDuffColorFilter monoFilter = new PorterDuffColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN);

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Camera cam3d = new Camera();
    private final Matrix mat3d = new Matrix();
    private final RectF dstRect = new RectF();
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private final SimpleDateFormat dateFmt = new SimpleDateFormat("EEEE, MMM d", Locale.getDefault());
    private String cachedTimeStr = "";
    private String cachedDateStr = "";
    private long lastClockMinute = -1L;
    private final Typeface lightTypeface;
    private final Typeface regularTypeface;

    public WMCanvasView(Context ctx, HostCallback cb) {
        super(ctx);
        this.callback = cb;
        this.density = ctx.getResources().getDisplayMetrics().density;
        this.touchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop();
        this.theme = WMTheme.load(ctx);
        for (int i = 0; i < 8; i++) acTileRects[i] = new RectF();
        for (int i = 0; i < 8; i++) ballWidgetRects[i] = new RectF();
        setWillNotDraw(false);
        setOverScrollMode(OVER_SCROLL_NEVER);

        lightTypeface = Typeface.create("sans-serif-light", Typeface.NORMAL);
        regularTypeface = Typeface.create("sans-serif", Typeface.NORMAL);

        NativeEngine.nativeInit();
        initTorch();
        refreshSystemStatus();
        reloadData();
        MediaFeedHelper.loadAsync(ctx, this::invalidate);
        startTicking();
    }

    private void initTorch() {
        try {
            CameraManager cm = (CameraManager) getContext().getSystemService(Context.CAMERA_SERVICE);
            if (cm != null) {
                for (String id : cm.getCameraIdList()) {
                    Boolean hasFlash = cm.getCameraCharacteristics(id)
                        .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);
                    if (Boolean.TRUE.equals(hasFlash)) { torchCamId = id; break; }
                }
            }
        } catch (Exception ignored) {}
    }

    public void toggleTorch() {
        if (torchCamId == null) {
            Toast.makeText(getContext(), "Flashlight unavailable", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            CameraManager cm = (CameraManager) getContext().getSystemService(Context.CAMERA_SERVICE);
            if (cm != null) { torchOn = !torchOn; cm.setTorchMode(torchCamId, torchOn); invalidate(); }
        } catch (Exception e) { torchOn = false; }
    }

    public void refreshSystemStatus() {
        try {
            Intent bat = getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bat != null) {
                int level = bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = bat.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                if (level >= 0 && scale > 0) batteryPct = Math.round((level * 100f) / scale);
                int status = bat.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                batteryCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL;
            }
        } catch (Exception ignored) {}
        try {
            ConnectivityManager cm = (ConnectivityManager) getContext().getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                NetworkInfo ni = cm.getNetworkInfo(ConnectivityManager.TYPE_WIFI);
                wifiConnected = ni != null && ni.isConnected();
            }
        } catch (Exception ignored) {}
    }

    public void reloadTheme() {
        this.theme = WMTheme.load(getContext());
        if (!theme.isW10() && actionCenterOpen) {
            actionCenterOpen = false;
            NativeEngine.nativeSetActionCenter(0f, true);
        }
        wallpaperBitmap = null;
        scaledWallpaper = null;
        cachedGradient = null;
        if (theme.wallpaperMode == WMTheme.WALLPAPER_CUSTOM) {
            try {
                File f = new File(getContext().getFilesDir(), "custom_wallpaper.jpg");
                if (f.exists()) wallpaperBitmap = BitmapFactory.decodeFile(f.getAbsolutePath());
            } catch (Exception ignored) {}
        } else if (theme.wallpaperMode == WMTheme.WALLPAPER_SYSTEM) {
            try {
                Drawable d = android.app.WallpaperManager.getInstance(getContext()).getDrawable();
                if (d instanceof BitmapDrawable) wallpaperBitmap = ((BitmapDrawable) d).getBitmap();
            } catch (Exception ignored) {}
        }
        prepareWallpaperCache();
        solveStartGrid();
        invalidate();
    }

    private void prepareWallpaperCache() {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (wallpaperBitmap != null) {
            float scale = Math.max((float) w / wallpaperBitmap.getWidth(), (float) h / wallpaperBitmap.getHeight()) * 1.06f;
            int bw = Math.max(w, Math.round(wallpaperBitmap.getWidth() * scale));
            int bh = Math.max(h, Math.round(wallpaperBitmap.getHeight() * scale));
            scaledWallpaper = Bitmap.createScaledBitmap(wallpaperBitmap, bw, bh, true);
        }
        if (theme.wallpaperMode >= WMTheme.WALLPAPER_GRADIENT_BLUE) {
            int c1 = 0xFF001E4E, c2 = 0xFF0078D7;
            if (theme.wallpaperMode == WMTheme.WALLPAPER_GRADIENT_SUNSET) { c1 = 0xFF3A0028; c2 = 0xFFE85D04; }
            else if (theme.wallpaperMode == WMTheme.WALLPAPER_GRADIENT_AURORA) { c1 = 0xFF042A2B; c2 = 0xFF00ABA9; }
            cachedGradient = new LinearGradient(0, 0, w, h, c1, c2, Shader.TileMode.CLAMP);
            cachedGradMode = theme.wallpaperMode; cachedGradW = w; cachedGradH = h;
        }
    }

    public void reloadData() {
        allApps = LauncherRepository.loadInstalledApps(getContext());
        tiles = LauncherRepository.loadTiles(getContext(), allApps);
        applySearchFilter(searchQuery);
        solveStartGrid();
        invalidate();
    }

    public void applySearchFilter(String query) {
        searchQuery = query != null ? query.trim() : "";
        filteredApps.clear();
        if (searchQuery.isEmpty()) {
            filteredApps.addAll(allApps);
        } else {
            List<int[]> scored = new ArrayList<>();
            for (int i = 0; i < allApps.size(); i++) {
                int s = NativeEngine.nativeFuzzyScore(allApps.get(i).label, searchQuery);
                if (s >= 0) scored.add(new int[]{i, s});
            }
            scored.sort((a, b) -> Integer.compare(b[1], a[1]));
            for (int[] p : scored) filteredApps.add(allApps.get(p[0]));
        }
        rebuildAppRows();
        invalidate();
    }

    public String getSearchQuery() { return searchQuery; }

    private void solveStartGrid() {
        int w = getWidth();
        if (w <= 0) return;
        float pad = 12f * density;
        float gap = Math.max(2f, theme.tileGapDp) * density;
        float gridW = w - pad * 2f;
        int n = tiles.size();
        if (n == 0) { startContentHeight = 0f; updateMaxScroll(); return; }
        int[] sizes = new int[n];
        for (int i = 0; i < n; i++) {
            int s = tiles.get(i).sizeType;
            if (!theme.isW10() && s == TileItem.SIZE_LARGE) s = TileItem.SIZE_WIDE;
            sizes[i] = s;
        }
        float[] rects = new float[n * 4];
        float totalH = NativeEngine.nativeSolveGrid(sizes, theme.columns, gridW, gap, rects);
        for (int i = 0; i < n; i++) {
            TileItem t = tiles.get(i);
            t.x = pad + rects[i * 4 + 0];
            t.y = rects[i * 4 + 1];
            t.w = rects[i * 4 + 2];
            t.h = rects[i * 4 + 3];
        }
        startContentHeight = totalH + 110f * density;
        updateMaxScroll();
    }

    private void rebuildAppRows() {
        appRows.clear();
        appRowY.clear();
        sectionOffsets.clear();
        float y = 76f * density;
        float headerH = 42f * density;
        float rowH = 54f * density;
        char lastSec = 0;
        boolean searching = !searchQuery.isEmpty();

        for (AppItem app : filteredApps) {
            if (!searching && app.sectionChar != lastSec) {
                lastSec = app.sectionChar;
                sectionOffsets.put(lastSec, y);
                appRows.add(Character.valueOf(lastSec));
                appRowY.add(y);
                y += headerH;
            }
            appRows.add(app);
            appRowY.add(y);
            y += rowH;
        }
        appsContentHeight = y + 48f * density;
        updateMaxScroll();
    }

    private void updateMaxScroll() {
        int h = getHeight();
        if (h <= 0) return;
        float viewH = h - 32f * density;
        NativeEngine.nativeSetMaxScroll(
            Math.max(0f, startContentHeight - viewH),
            Math.max(0f, appsContentHeight - viewH)
        );
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        prepareWallpaperCache();
        solveStartGrid();
        rebuildAppRows();
    }

    public void startTicking() {
        if (!frameScheduled) {
            frameScheduled = true;
            lastFrameNs = System.nanoTime();
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    public void stopTicking() {
        frameScheduled = false;
        Choreographer.getInstance().removeFrameCallback(this);
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!frameScheduled) return;
        float dt = (frameTimeNanos - lastFrameNs) / 1_000_000_000f;
        lastFrameNs = frameTimeNanos;
        if (dt <= 0f || dt > 0.1f) dt = 0.016f;
        float simDt = dt * Math.max(0.1f, theme.animSpeed);

        int animating = NativeEngine.nativeStep(simDt, phys);
        boolean anyFlipping = false;
        if (theme.liveTileFlip && !editMode) {
            for (TileItem t : tiles) {
                if (!t.isLiveCapable()) continue;
                t.nextFlipAt -= simDt;
                if (t.nextFlipAt <= 0f) {
                    anyFlipping = true;
                    t.flipPhase += simDt * 1.8f;
                    if (t.flipPhase >= 1.0f) {
                        t.flipPhase = 0f;
                        t.showingBack = !t.showingBack;
                        if (t.showingBack) {
                            String lbl = t.label != null ? t.label.toLowerCase() : "";
                            if (lbl.contains("photo") || lbl.contains("gallery")) MediaFeedHelper.nextPhoto();
                            else if (lbl.contains("video") || lbl.contains("player")) MediaFeedHelper.nextVideo();
                            else if (lbl.contains("file") || lbl.contains("explorer")) MediaFeedHelper.nextFile();
                        }
                        t.nextFlipAt = t.showingBack ? 3.2f : (5.5f + (Math.abs(t.id.hashCode()) % 5));
                    }
                }
            }
        }
        long curMin = System.currentTimeMillis() / 60000L;
        boolean clockChanged = (curMin != lastClockMinute);
        if (clockChanged) {
            lastClockMinute = curMin;
            Date now = new Date();
            cachedTimeStr = timeFmt.format(now);
            cachedDateStr = dateFmt.format(now);
        }
        float targetAppScale = (pressedAppIdx >= 0) ? 0.965f : 1.0f;
        appPressScale += (targetAppScale - appPressScale) * Math.min(1f, dt * 18f);
        if (animating != 0 || anyFlipping || clockChanged || Math.abs(targetAppScale - appPressScale) > 0.002f) {
            callback.onPageProgress(phys[0]);
            invalidate();
        }
        Choreographer.getInstance().postFrameCallback(this);
    }

    public boolean handleBackPressed() {
        if (ballMenuOpen) { ballMenuOpen = false; invalidate(); return true; }
        if (actionCenterOpen) {
            actionCenterOpen = false;
            NativeEngine.nativeSetActionCenter(0f, false);
            return true;
        }
        if (jumpListOpen) { jumpListOpen = false; invalidate(); return true; }
        if (editMode) {
            editMode = false; selectedEditTileIdx = -1;
            LauncherRepository.saveTiles(getContext(), tiles);
            invalidate(); return true;
        }
        if (!searchQuery.isEmpty()) { applySearchFilter(""); return true; }
        if (phys[0] > 0.1f) { NativeEngine.nativeSetPageTarget(0f, 0f); return true; }
        return false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        canvas.drawColor(theme.bgColor());
        if (theme.wallpaperMode >= WMTheme.WALLPAPER_GRADIENT_BLUE) {
            if (cachedGradient == null || cachedGradMode != theme.wallpaperMode || cachedGradW != w || cachedGradH != h) {
                prepareWallpaperCache();
            }
            paint.setShader(cachedGradient);
            paint.setAlpha(255);
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
        } else if (theme.hasWallpaper() && scaledWallpaper != null) {
            float bw = scaledWallpaper.getWidth(), bh = scaledWallpaper.getHeight();
            float px = theme.wallpaperParallax ? (-phys[0] * (bw - w) * 0.45f) : (-(bw - w) * 0.5f);
            float py = -(h - bh) * 0.5f;
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(255);
            canvas.drawBitmap(scaledWallpaper, px, py, paint);
            paint.setColor(Color.argb(theme.wallpaperDim, theme.darkMode ? 0 : 255, theme.darkMode ? 0 : 255, theme.darkMode ? 0 : 255));
            canvas.drawRect(0, 0, w, h, paint);
        }

        float pageX = phys[0];
        float startX = -pageX * w, appsX = (1f - pageX) * w;

        if (startX + w > -10 && startX < w + 10) {
            canvas.save(); canvas.translate(startX, 0f); drawStartScreen(canvas, w, h); canvas.restore();
        }
        if (appsX < w + 10 && appsX + w > -10) {
            canvas.save(); canvas.translate(appsX, 0f); drawAllApps(canvas, w, h); canvas.restore();
        }

        if (jumpListOpen) drawJumpListOverlay(canvas, w, h);
        if (theme.isW10() && phys[6] > 0.01f) drawActionCenter(canvas, w, h, phys[6]);
        if (theme.gesturesBallEnabled) drawGesturesBall(canvas, w, h);
    }

    private void drawStartScreen(Canvas canvas, int w, int h) {
        float topPad = 36f * density;
        float scrollY = phys[1];
        float dockH = theme.isW10() ? 54f * density : 0f;

        canvas.save();
        canvas.clipRect(0, 0, w, h - dockH);
        canvas.translate(0f, topPad - scrollY);

        for (int i = 0; i < tiles.size(); i++) {
            TileItem t = tiles.get(i);
            if (t.y + t.h - scrollY + topPad < -50 || t.y - scrollY + topPad > h) continue;

            canvas.save();
            float cx = t.x + t.w * 0.5f, cy = t.y + t.h * 0.5f;
            if (editMode) {
                canvas.scale(i == selectedEditTileIdx ? 1.03f : 0.92f, i == selectedEditTileIdx ? 1.03f : 0.92f, cx, cy);
            } else if (i == pressedTileIdx) {
                cam3d.save(); cam3d.rotateX(phys[3]); cam3d.rotateY(phys[4]); cam3d.getMatrix(mat3d); cam3d.restore();
                mat3d.preTranslate(-cx, -cy); mat3d.postTranslate(cx, cy);
                canvas.concat(mat3d);
                canvas.scale(phys[5], phys[5], cx, cy);
            }

            boolean drawBack = t.showingBack;
            if (t.flipPhase > 0f && !editMode) {
                float angle = t.flipPhase * 180f;
                if (angle > 90f) { drawBack = !t.showingBack; angle = 180f - angle; }
                canvas.scale(1.0f, Math.max(0.05f, (float) Math.cos(Math.toRadians(angle))), cx, cy);
            }

            drawTile(canvas, t, drawBack, editMode && i != selectedEditTileIdx);

            if (editMode && i == selectedEditTileIdx) {
                float r = 13f * density;
                unpinBtnRect.set(t.x + t.w - r * 2.1f, t.y - r * 0.2f, t.x + t.w + r * 0.2f, t.y + r * 2.0f);
                paint.setColor(0xFFFFFFFF); canvas.drawCircle(unpinBtnRect.centerX(), unpinBtnRect.centerY(), r, paint);
                paint.setColor(0xFF000000); paint.setStrokeWidth(2f * density);
                float d = 4.5f * density;
                canvas.drawLine(unpinBtnRect.centerX() - d, unpinBtnRect.centerY() - d, unpinBtnRect.centerX() + d, unpinBtnRect.centerY() + d, paint);
                canvas.drawLine(unpinBtnRect.centerX() + d, unpinBtnRect.centerY() - d, unpinBtnRect.centerX() - d, unpinBtnRect.centerY() + d, paint);

                resizeBtnRect.set(t.x + t.w - r * 2.1f, t.y + t.h - r * 2.0f, t.x + t.w + r * 0.2f, t.y + t.h + r * 0.2f);
                paint.setColor(0xFFFFFFFF); canvas.drawCircle(resizeBtnRect.centerX(), resizeBtnRect.centerY(), r, paint);
                paint.setColor(0xFF000000);
                float rd = 4.5f * density;
                canvas.drawLine(resizeBtnRect.centerX() - rd, resizeBtnRect.centerY() + rd, resizeBtnRect.centerX() + rd, resizeBtnRect.centerY() - rd, paint);
            }
            canvas.restore();
        }

        if (!theme.isW10()) {
            // WP8.1 Bottom-right Circular Arrow to All Apps
            float arrowR = 20f * density;
            float arrowCx = w - 16f * density - arrowR;
            float arrowCy = Math.max(h - topPad - 24f * density, startContentHeight - 44f * density);
            arrowToAppsRect.set(arrowCx - arrowR - 10 * density, arrowCy - arrowR - 10 * density,
                                arrowCx + arrowR + 10 * density, arrowCy + arrowR + 10 * density);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(2f * density); paint.setColor(theme.fgColor());
            canvas.drawCircle(arrowCx, arrowCy, arrowR, paint);
            paint.setStyle(Paint.Style.FILL);
            float aw = 7f * density;
            canvas.drawLine(arrowCx - aw, arrowCy, arrowCx + aw, arrowCy, paint);
            canvas.drawLine(arrowCx + aw * 0.3f, arrowCy - aw * 0.6f, arrowCx + aw, arrowCy, paint);
            canvas.drawLine(arrowCx + aw * 0.3f, arrowCy + aw * 0.6f, arrowCx + aw, arrowCy, paint);
        }
        canvas.restore();

        if (theme.isW10()) {
            float dockY = h - dockH;
            paint.setColor(0xCC0C1016); canvas.drawRect(0, dockY, w, h, paint);
            paint.setColor(0x33FFFFFF); canvas.drawRect(0, dockY, w, dockY + 1f * density, paint);

            float pad = 12f * density;
            allAppsPillRect.set(w - pad - 96f * density, dockY + 9f * density, w - pad, h - 9f * density);
            actionTriggerRect.set(allAppsPillRect.left - 44f * density, dockY + 9f * density, allAppsPillRect.left - 8f * density, h - 9f * density);
            cortanaBarRect.set(pad, dockY + 9f * density, actionTriggerRect.left - 8f * density, h - 9f * density);

            paint.setColor(0x28FFFFFF); canvas.drawRect(cortanaBarRect, paint);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.5f * density); paint.setColor(theme.accentColor);
            canvas.drawCircle(cortanaBarRect.left + 16f * density, cortanaBarRect.centerY(), 6.5f * density, paint);
            paint.setStyle(Paint.Style.FILL);
            textPaint.setTypeface(regularTypeface); textPaint.setTextSize(13.5f * density);
            textPaint.setTextAlign(Paint.Align.LEFT); textPaint.setColor(0xFFD0D8E0);
            canvas.drawText("Ask me anything", cortanaBarRect.left + 30f * density, cortanaBarRect.centerY() + 4.5f * density, textPaint);

            paint.setColor(0x28FFFFFF); canvas.drawRect(actionTriggerRect, paint);
            paint.setColor(0xFFFFFFFF);
            float acx = actionTriggerRect.centerX(), acy = actionTriggerRect.centerY();
            canvas.drawRect(acx - 7 * density, acy - 5 * density, acx + 7 * density, acy - 3 * density, paint);
            canvas.drawRect(acx - 7 * density, acy - 1 * density, acx + 7 * density, acy + 1 * density, paint);
            canvas.drawRect(acx - 7 * density, acy + 3 * density, acx + 7 * density, acy + 5 * density, paint);

            paint.setColor(theme.accentColor); canvas.drawRect(allAppsPillRect, paint);
            textPaint.setColor(0xFFFFFFFF); textPaint.setTextSize(13f * density); textPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("All apps →", allAppsPillRect.centerX(), allAppsPillRect.centerY() + 4.5f * density, textPaint);
        }
    }

    private void drawTile(Canvas canvas, TileItem t, boolean back, boolean dimmed) {
        int baseColor = t.customColor != 0 ? t.customColor : theme.accentColor;
        if ("@flashlight".equals(t.actionType) && torchOn) baseColor = 0xFFFFB900;
        int fill = theme.wallpaperOverlap ? theme.tileFill(baseColor) : (baseColor | 0xFF000000);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(fill);
        if (dimmed) paint.setAlpha(Math.round(Color.alpha(fill) * 0.45f));
        float rad = theme.tileRadiusDp * density;
        if (rad > 0.5f) {
            dstRect.set(t.x, t.y, t.x + t.w, t.y + t.h);
            canvas.drawRoundRect(dstRect, rad, rad, paint);
        } else {
            canvas.drawRect(t.x, t.y, t.x + t.w, t.y + t.h, paint);
        }
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha(255);

        if (theme.isW10()) {
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1f * density); paint.setColor(0x28FFFFFF);
            if (rad > 0.5f) { dstRect.set(t.x, t.y, t.x + t.w, t.y + t.h); canvas.drawRoundRect(dstRect, rad, rad, paint); }
            else canvas.drawRect(t.x, t.y, t.x + t.w, t.y + t.h, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(255);
        }

        float pad = 9f * density;
        textPaint.setColor(0xFFFFFFFF);

        if ("@clock".equals(t.actionType)) {
            if (!back) {
                textPaint.setTypeface(lightTypeface);
                textPaint.setTextSize(t.sizeType == TileItem.SIZE_SMALL ? 14f * density : 38f * density);
                textPaint.setTextAlign(Paint.Align.LEFT);
                canvas.drawText(cachedTimeStr, t.x + pad, t.y + t.h * 0.54f, textPaint);
                if (t.sizeType != TileItem.SIZE_SMALL) {
                    textPaint.setTypeface(regularTypeface); textPaint.setTextSize(13f * density);
                    canvas.drawText(cachedDateStr, t.x + pad, t.y + t.h - pad, textPaint);
                }
            } else {
                textPaint.setTypeface(lightTypeface); textPaint.setTextSize(16f * density); textPaint.setTextAlign(Paint.Align.LEFT);
                canvas.drawText(cachedDateStr, t.x + pad, t.y + t.h * 0.42f, textPaint);
                textPaint.setTypeface(regularTypeface); textPaint.setTextSize(12f * density);
                canvas.drawText("Battery " + batteryPct + "% • " + (wifiConnected ? "Wi-Fi On" : "Offline"), t.x + pad, t.y + t.h - pad, textPaint);
            }
            return;
        }

        if ("@battery".equals(t.actionType)) {
            textPaint.setTypeface(lightTypeface);
            textPaint.setTextSize(t.sizeType == TileItem.SIZE_SMALL ? 16f * density : 32f * density);
            textPaint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(batteryPct + "%", t.x + pad, t.y + t.h * 0.52f, textPaint);
            if (t.sizeType != TileItem.SIZE_SMALL) {
                textPaint.setTypeface(regularTypeface); textPaint.setTextSize(11.5f * density);
                canvas.drawText(batteryCharging ? "Charging" : "Battery", t.x + pad, t.y + t.h - pad, textPaint);
            }
            return;
        }

        if ("@wifi".equals(t.actionType) || "@bluetooth".equals(t.actionType)
                || "@flashlight".equals(t.actionType) || "@settings".equals(t.actionType)) {
            drawSystemGlyph(canvas, t);
            if (t.sizeType != TileItem.SIZE_SMALL && theme.showTileLabels) {
                textPaint.setTypeface(regularTypeface); textPaint.setTextSize(12f * density); textPaint.setTextAlign(Paint.Align.LEFT);
                String sub = "@flashlight".equals(t.actionType) ? (torchOn ? "Flashlight ON" : "Flashlight") : t.label;
                canvas.drawText(sub, t.x + pad, t.y + t.h - pad, textPaint);
            }
            return;
        }

        if (!back) {
            float iconS = Math.min(t.w, t.h) * (t.sizeType == TileItem.SIZE_SMALL ? 0.55f : 0.44f);
            float cx = t.x + t.w * 0.5f, cy = t.y + t.h * (t.sizeType == TileItem.SIZE_SMALL ? 0.5f : 0.40f);
            int eff = theme.effectiveIconMode();
            Bitmap bmp = (eff == WMTheme.ICON_MONOCHROME && t.fgIcon != null) ? t.fgIcon : t.icon;
            if (bmp != null) {
                dstRect.set(cx - iconS * 0.5f, cy - iconS * 0.5f, cx + iconS * 0.5f, cy + iconS * 0.5f);
                paint.setColor(0xFFFFFFFF);
                paint.setAlpha(255);
                if (eff == WMTheme.ICON_MONOCHROME) paint.setColorFilter(monoFilter);
                canvas.drawBitmap(bmp, null, dstRect, paint);
                paint.setColorFilter(null);
            }
            if (t.sizeType != TileItem.SIZE_SMALL && theme.showTileLabels) {
                textPaint.setTypeface(regularTypeface); textPaint.setTextSize(12f * density); textPaint.setTextAlign(Paint.Align.LEFT);
                float maxW = t.w - pad * 2f;
                if (t.ellipsizedLabel == null || Math.abs(t.cachedLabelW - maxW) > 1f) {
                    t.ellipsizedLabel = ellipsize(t.label, maxW, textPaint);
                    t.cachedLabelW = maxW;
                }
                canvas.drawText(t.ellipsizedLabel, t.x + pad, t.y + t.h - pad, textPaint);
            }
        } else {
            String low = t.label != null ? t.label.toLowerCase() : "";
            if ((low.contains("photo") || low.contains("gallery") || low.contains("album")) && MediaFeedHelper.currentPhoto() != null) {
                Bitmap pBmp = MediaFeedHelper.currentPhoto();
                dstRect.set(t.x, t.y, t.x + t.w, t.y + t.h);
                paint.setColor(0xFFFFFFFF); paint.setAlpha(255);
                canvas.drawBitmap(pBmp, null, dstRect, paint);
                paint.setColor(0x66000000);
                canvas.drawRect(t.x, t.y + t.h - 26f * density, t.x + t.w, t.y + t.h, paint);
                textPaint.setTypeface(regularTypeface); textPaint.setTextSize(12f * density); textPaint.setTextAlign(Paint.Align.LEFT);
                canvas.drawText(t.label, t.x + pad, t.y + t.h - pad, textPaint);
            } else if (low.contains("video") || low.contains("player") || low.contains("vlc")) {
                textPaint.setTypeface(lightTypeface); textPaint.setTextSize(15f * density); textPaint.setTextAlign(Paint.Align.LEFT);
                canvas.drawText("Recent Video", t.x + pad, t.y + t.h * 0.36f, textPaint);
                textPaint.setTypeface(regularTypeface); textPaint.setTextSize(12f * density);
                canvas.drawText(ellipsize(MediaFeedHelper.currentVideo(), t.w - pad * 2f, textPaint), t.x + pad, t.y + t.h - pad, textPaint);
            } else if (low.contains("file") || low.contains("explorer") || low.contains("mfiles")) {
                textPaint.setTypeface(lightTypeface); textPaint.setTextSize(15f * density); textPaint.setTextAlign(Paint.Align.LEFT);
                canvas.drawText("Recent File", t.x + pad, t.y + t.h * 0.36f, textPaint);
                textPaint.setTypeface(regularTypeface); textPaint.setTextSize(12f * density);
                canvas.drawText(ellipsize(MediaFeedHelper.currentFile(), t.w - pad * 2f, textPaint), t.x + pad, t.y + t.h - pad, textPaint);
            } else {
                textPaint.setTypeface(lightTypeface);
                textPaint.setTextSize(t.sizeType == TileItem.SIZE_SMALL ? 11f * density : 16f * density);
                textPaint.setTextAlign(Paint.Align.LEFT);
                canvas.drawText(ellipsize(t.label, t.w - pad * 2f, textPaint), t.x + pad, t.y + t.h * 0.48f, textPaint);
                if (t.sizeType != TileItem.SIZE_SMALL) {
                    textPaint.setTypeface(regularTypeface); textPaint.setTextSize(11f * density);
                    canvas.drawText(theme.isW10() ? "Windows 10 Live Tile" : "Tap to launch", t.x + pad, t.y + t.h - pad, textPaint);
                }
            }
        }
    }

    private boolean drawAdaptedGlyph(Canvas canvas, String idStr, String labelStr, float cx, float cy, float r, boolean fluent) {
        String id = idStr != null ? idStr.toLowerCase() : "";
        String lbl = labelStr != null ? labelStr.toLowerCase() : "";
        float sw = Math.max(1.5f * density, r * 0.12f);

        if (id.contains("phone") || lbl.contains("phone") || lbl.contains("dialer")) {
            if (fluent) { paint.setColor(0x55FFFFFF); canvas.drawRoundRect(new RectF(cx - r * 0.9f, cy - r * 0.9f, cx + r * 0.9f, cy + r * 0.9f), r * 0.4f, r * 0.4f, paint); }
            paint.setColor(0xFFFFFFFF); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(sw);
            canvas.drawArc(new RectF(cx - r * 0.7f, cy - r * 0.7f, cx + r * 0.7f, cy + r * 0.7f), 140, 140, false, paint);
            paint.setStyle(Paint.Style.FILL);
            return true;
        }
        if (id.contains("msg") || lbl.contains("messag") || lbl.contains("sms") || lbl.contains("whatsapp") || lbl.contains("telegram")) {
            if (fluent) { paint.setColor(0x55FFFFFF); canvas.drawRoundRect(new RectF(cx - r, cy - r * 0.65f, cx + r, cy + r * 0.45f), r * 0.35f, r * 0.35f, paint); }
            paint.setColor(0xFFFFFFFF); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(sw);
            canvas.drawRoundRect(new RectF(cx - r, cy - r * 0.65f, cx + r, cy + r * 0.45f), fluent ? r * 0.35f : 0f, fluent ? r * 0.35f : 0f, paint);
            paint.setStyle(Paint.Style.FILL);
            return true;
        }
        if (id.contains("cam") || lbl.contains("camera")) {
            if (fluent) { paint.setColor(0x55FFFFFF); canvas.drawRoundRect(new RectF(cx - r, cy - r * 0.55f, cx + r, cy + r * 0.65f), r * 0.25f, r * 0.25f, paint); }
            paint.setColor(0xFFFFFFFF); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(sw);
            canvas.drawRoundRect(new RectF(cx - r, cy - r * 0.55f, cx + r, cy + r * 0.65f), fluent ? r * 0.25f : 0f, fluent ? r * 0.25f : 0f, paint);
            canvas.drawCircle(cx, cy + r * 0.05f, r * 0.35f, paint);
            paint.setStyle(Paint.Style.FILL);
            return true;
        }
        if (id.contains("browser") || lbl.contains("edge") || lbl.contains("chrome") || lbl.contains("browser")) {
            if (fluent) { paint.setColor(0x6600E5FF); canvas.drawCircle(cx, cy, r * 0.85f, paint); }
            paint.setColor(0xFFFFFFFF); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(sw);
            canvas.drawCircle(cx, cy, r * 0.85f, paint);
            canvas.drawLine(cx - r * 0.85f, cy, cx + r * 0.85f, cy, paint);
            paint.setStyle(Paint.Style.FILL);
            return true;
        }
        if (lbl.contains("photo") || lbl.contains("gallery")) {
            if (fluent) { paint.setColor(0x55FFFFFF); canvas.drawRoundRect(new RectF(cx - r, cy - r * 0.7f, cx + r, cy + r * 0.7f), r * 0.2f, r * 0.2f, paint); }
            paint.setColor(0xFFFFFFFF); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(sw);
            canvas.drawRect(cx - r, cy - r * 0.7f, cx + r, cy + r * 0.7f, paint);
            canvas.drawLine(cx - r * 0.7f, cy + r * 0.45f, cx - r * 0.1f, cy - r * 0.15f, paint);
            canvas.drawLine(cx - r * 0.1f, cy - r * 0.15f, cx + r * 0.7f, cy + r * 0.45f, paint);
            paint.setStyle(Paint.Style.FILL);
            return true;
        }
        if (lbl.contains("music") || lbl.contains("spotify") || lbl.contains("audio")) {
            if (fluent) { paint.setColor(0x55FFFFFF); canvas.drawCircle(cx, cy, r * 0.85f, paint); }
            paint.setColor(0xFFFFFFFF); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(sw);
            canvas.drawLine(cx - r * 0.15f, cy + r * 0.4f, cx - r * 0.15f, cy - r * 0.6f, paint);
            canvas.drawLine(cx - r * 0.15f, cy - r * 0.6f, cx + r * 0.5f, cy - r * 0.45f, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx - r * 0.35f, cy + r * 0.4f, r * 0.22f, paint);
            return true;
        }
        if (lbl.contains("video") || lbl.contains("youtube") || lbl.contains("player")) {
            if (fluent) { paint.setColor(0x55FFFFFF); canvas.drawRoundRect(new RectF(cx - r, cy - r * 0.68f, cx + r, cy + r * 0.68f), r * 0.2f, r * 0.2f, paint); }
            paint.setColor(0xFFFFFFFF); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(sw);
            canvas.drawRect(cx - r, cy - r * 0.68f, cx + r, cy + r * 0.68f, paint);
            paint.setStyle(Paint.Style.FILL);
            Path tri = new Path();
            tri.moveTo(cx - r * 0.25f, cy - r * 0.35f); tri.lineTo(cx + r * 0.42f, cy); tri.lineTo(cx - r * 0.25f, cy + r * 0.35f); tri.close();
            canvas.drawPath(tri, paint);
            return true;
        }
        if (lbl.contains("file") || lbl.contains("explorer") || lbl.contains("mfiles")) {
            if (fluent) { paint.setColor(0x66FFB900); canvas.drawRoundRect(new RectF(cx - r, cy - r * 0.55f, cx + r, cy + r * 0.7f), r * 0.2f, r * 0.2f, paint); }
            paint.setColor(0xFFFFFFFF); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(sw);
            canvas.drawRect(cx - r, cy - r * 0.55f, cx + r, cy + r * 0.7f, paint);
            paint.setStyle(Paint.Style.FILL);
            return true;
        }
        if (lbl.contains("setting")) {
            if (fluent) { paint.setColor(0x55FFFFFF); canvas.drawCircle(cx, cy, r * 0.82f, paint); }
            paint.setColor(0xFFFFFFFF); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(sw);
            canvas.drawCircle(cx, cy, r * 0.52f, paint);
            paint.setStyle(Paint.Style.FILL);
            return true;
        }
        paint.setStyle(Paint.Style.FILL);
        return false;
    }

    private void drawSystemGlyph(Canvas canvas, TileItem t) {
        float cx = t.x + t.w * 0.5f, cy = t.y + t.h * (t.sizeType == TileItem.SIZE_SMALL ? 0.5f : 0.44f);
        float r = Math.min(t.w, t.h) * 0.22f;
        paint.setColor(0xFFFFFFFF); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(2.2f * density);
        if ("@wifi".equals(t.actionType)) {
            RectF arc = new RectF();
            for (int k = 1; k <= 3; k++) {
                float kr = r * k * 0.45f;
                arc.set(cx - kr, cy + r * 0.35f - kr, cx + kr, cy + r * 0.35f + kr);
                canvas.drawArc(arc, 225, 90, false, paint);
            }
            paint.setStyle(Paint.Style.FILL); canvas.drawCircle(cx, cy + r * 0.45f, 2.2f * density, paint);
        } else if ("@bluetooth".equals(t.actionType)) {
            canvas.drawLine(cx, cy - r, cx, cy + r, paint);
            canvas.drawLine(cx, cy - r, cx + r * 0.6f, cy - r * 0.4f, paint);
            canvas.drawLine(cx + r * 0.6f, cy - r * 0.4f, cx - r * 0.5f, cy + r * 0.4f, paint);
            canvas.drawLine(cx, cy + r, cx + r * 0.6f, cy + r * 0.4f, paint);
            canvas.drawLine(cx + r * 0.6f, cy + r * 0.4f, cx - r * 0.5f, cy - r * 0.4f, paint);
        } else if ("@flashlight".equals(t.actionType)) {
            canvas.drawRect(cx - r * 0.4f, cy - r * 0.8f, cx + r * 0.4f, cy - r * 0.3f, paint);
            canvas.drawRect(cx - r * 0.22f, cy - r * 0.3f, cx + r * 0.22f, cy + r * 0.8f, paint);
        } else if ("@settings".equals(t.actionType)) {
            canvas.drawCircle(cx, cy, r * 0.52f, paint);
            for (int a = 0; a < 8; a++) {
                double rad = Math.toRadians(a * 45);
                canvas.drawLine(cx + (float) Math.cos(rad) * r * 0.52f, cy + (float) Math.sin(rad) * r * 0.52f,
                    cx + (float) Math.cos(rad) * r * 0.88f, cy + (float) Math.sin(rad) * r * 0.88f, paint);
            }
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawAllApps(Canvas canvas, int w, int h) {
        float topPad = 36f * density, scrollY = phys[2], barY = topPad, barH = 44f * density;
        paint.setColor(theme.darkMode ? 0xDD0A0E14 : 0xDDF3F3F3);
        canvas.drawRect(0, 0, w, barY + barH + 8f * density, paint);

        float pad = 12f * density;
        backToStartRect.set(pad, barY, pad + 38f * density, barY + barH);
        settingsBtnRect.set(w - pad - 38f * density, barY, w - pad, barY + barH);
        searchBoxRect.set(backToStartRect.right + 8f * density, barY + 4f * density,
                          settingsBtnRect.left - 8f * density, barY + barH - 4f * density);

        paint.setColor(theme.fgColor()); paint.setStrokeWidth(2f * density);
        float bcx = backToStartRect.centerX(), bcy = backToStartRect.centerY();
        canvas.drawLine(bcx - 8 * density, bcy, bcx + 8 * density, bcy, paint);
        canvas.drawLine(bcx - 8 * density, bcy, bcx - 2 * density, bcy - 6 * density, paint);
        canvas.drawLine(bcx - 8 * density, bcy, bcx - 2 * density, bcy + 6 * density, paint);

        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.4f * density);
        paint.setColor(searchQuery.isEmpty() ? theme.subFgColor() : theme.accentColor);
        canvas.drawRect(searchBoxRect, paint); paint.setStyle(Paint.Style.FILL);
        if (phys[0] < 0.92f) {
            textPaint.setTypeface(regularTypeface); textPaint.setTextSize(14.5f * density); textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setColor(searchQuery.isEmpty() ? theme.subFgColor() : theme.fgColor());
            canvas.drawText(searchQuery.isEmpty() ? "Search apps" : searchQuery,
                searchBoxRect.left + 12f * density, searchBoxRect.centerY() + 5f * density, textPaint);
        }

        float scx = settingsBtnRect.centerX(), scy = settingsBtnRect.centerY();
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.8f * density); paint.setColor(theme.fgColor());
        canvas.drawCircle(scx, scy, 6.5f * density, paint);
        for (int a = 0; a < 8; a++) {
            double rad = Math.toRadians(a * 45);
            canvas.drawLine(scx + (float) Math.cos(rad) * 6.5f * density, scy + (float) Math.sin(rad) * 6.5f * density,
                scx + (float) Math.cos(rad) * 10f * density, scy + (float) Math.sin(rad) * 10f * density, paint);
        }
        paint.setStyle(Paint.Style.FILL);

        canvas.save();
        canvas.clipRect(0, barY + barH + 4f * density, w, h);
        canvas.translate(0f, topPad - scrollY);

        float boxS = 34f * density, iconS = 36f * density;
        int eff = theme.effectiveIconMode();
        for (int i = 0; i < appRows.size(); i++) {
            float ry = appRowY.get(i);
            if (ry + 60f * density - scrollY + topPad < barY + barH || ry - scrollY + topPad > h + 40) continue;

            Object row = appRows.get(i);
            if (row instanceof Character) {
                char ch = (Character) row;
                if (theme.isW10()) {
                    paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.4f * density); paint.setColor(theme.accentColor);
                    canvas.drawRect(pad, ry + 4f * density, pad + boxS, ry + 4f * density + boxS, paint);
                    paint.setStyle(Paint.Style.FILL); textPaint.setColor(theme.accentColor);
                } else {
                    paint.setColor(theme.accentColor);
                    canvas.drawRect(pad, ry + 4f * density, pad + boxS, ry + 4f * density + boxS, paint);
                    textPaint.setColor(0xFFFFFFFF);
                }
                textPaint.setTypeface(lightTypeface); textPaint.setTextSize(20f * density); textPaint.setTextAlign(Paint.Align.LEFT);
                canvas.drawText(String.valueOf(ch), pad + 8f * density, ry + 4f * density + boxS - 7f * density, textPaint);
            } else {
                AppItem app = (AppItem) row;
                canvas.save();
                if (i == pressedAppIdx) {
                    canvas.scale(appPressScale, appPressScale, w * 0.5f, ry + 25f * density);
                    paint.setColor(0x22FFFFFF);
                    canvas.drawRect(pad, ry + 4f * density, w - pad, ry + 50f * density, paint);
                }
                paint.setColor(theme.accentColor);
                canvas.drawRect(pad, ry + 8f * density, pad + iconS, ry + 8f * density + iconS, paint);
                Bitmap bmp = (eff == WMTheme.ICON_MONOCHROME && app.fgIcon != null) ? app.fgIcon : app.icon;
                if (bmp != null) {
                    dstRect.set(pad + 3f * density, ry + 11f * density, pad + iconS - 3f * density, ry + 8f * density + iconS - 3f * density);
                    paint.setColor(0xFFFFFFFF);
                    paint.setAlpha(255);
                    if (eff == WMTheme.ICON_MONOCHROME) paint.setColorFilter(monoFilter);
                    canvas.drawBitmap(bmp, null, dstRect, paint);
                    paint.setColorFilter(null);
                }
                textPaint.setTypeface(lightTypeface); textPaint.setTextSize(17.5f * density);
                textPaint.setColor(theme.fgColor()); textPaint.setTextAlign(Paint.Align.LEFT);
                float maxAppW = w - pad * 2f - iconS - 16f * density;
                if (app.ellipsizedLabel == null || Math.abs(app.cachedLabelW - maxAppW) > 1f) {
                    app.ellipsizedLabel = ellipsize(app.label, maxAppW, textPaint);
                    app.cachedLabelW = maxAppW;
                }
                canvas.drawText(app.ellipsizedLabel, pad + iconS + 14f * density, ry + 32f * density, textPaint);
                canvas.restore();
            }
        }
        canvas.restore();
    }

    private void drawActionCenter(Canvas canvas, int w, int h, float progress) {
        float panelH = Math.min(h * 0.58f, 360f * density);
        float topY = -panelH * (1f - progress);
        paint.setColor(Color.argb(Math.round(180 * progress), 0, 0, 0)); canvas.drawRect(0, 0, w, h, paint);
        paint.setColor(0xF0121822); canvas.drawRect(0, topY, w, topY + panelH, paint);

        float pad = 14f * density;
        textPaint.setTypeface(lightTypeface); textPaint.setTextSize(22f * density); textPaint.setTextAlign(Paint.Align.LEFT); textPaint.setColor(0xFFFFFFFF);
        canvas.drawText("Action Center", pad, topY + 52f * density, textPaint);
        textPaint.setTypeface(regularTypeface); textPaint.setTextSize(12.5f * density); textPaint.setColor(0xFFB0BEC5);
        canvas.drawText("Battery " + batteryPct + "% • " + (wifiConnected ? "Wi-Fi Connected" : "Wi-Fi Off"), pad, topY + 74f * density, textPaint);

        String[] labels = {"Wi-Fi", "Bluetooth", "Flashlight", "Battery", "Location", "Display", "Sound", "All Settings"};
        boolean[] active = {wifiConnected, false, torchOn, batteryCharging, false, false, false, false};
        float gap = 8f * density, cw = (w - pad * 2f - gap * 3f) / 4f, ch = 64f * density, gridTop = topY + 94f * density;

        for (int i = 0; i < 8; i++) {
            float x = pad + (i % 4) * (cw + gap), y = gridTop + (i / 4) * (ch + gap);
            acTileRects[i].set(x, y, x + cw, y + ch);
            paint.setColor(active[i] ? theme.accentColor : 0xFF252D3A);
            canvas.drawRect(acTileRects[i], paint);
            textPaint.setTypeface(regularTypeface); textPaint.setTextSize(12f * density); textPaint.setColor(0xFFFFFFFF); textPaint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(labels[i], x + 8f * density, y + ch - 10f * density, textPaint);
        }

        acCollapseRect.set(0, topY + panelH - 42f * density, w, topY + panelH);
        paint.setColor(0xFF1B222D); canvas.drawRect(acCollapseRect, paint);
        textPaint.setTextAlign(Paint.Align.CENTER); textPaint.setColor(0xFFD0D8E0);
        canvas.drawText("▲  Collapse", w * 0.5f, acCollapseRect.centerY() + 5f * density, textPaint);
    }

    private void drawJumpListOverlay(Canvas canvas, int w, int h) {
        paint.setColor(theme.darkMode ? 0xEE0A0E14 : 0xEEF3F3F3); canvas.drawRect(0, 0, w, h, paint);
        float pad = 20f * density, gap = 10f * density, cell = (w - pad * 2f - gap * 3f) / 4f, startY = 56f * density;
        String chars = "#abcdefghijklmnopqrstuvwxyz";
        for (int i = 0; i < chars.length(); i++) {
            char c = chars.charAt(i);
            float x = pad + (i % 4) * (cell + gap), y = startY + (i / 4) * (cell + gap);
            boolean has = sectionOffsets.containsKey(c);
            paint.setStyle(has ? Paint.Style.FILL : Paint.Style.STROKE); paint.setStrokeWidth(1.5f * density);
            paint.setColor(has ? theme.accentColor : (theme.darkMode ? 0xFF333C4A : 0xFFCCCCCC));
            canvas.drawRect(x, y, x + cell, y + cell, paint); paint.setStyle(Paint.Style.FILL);
            textPaint.setTypeface(lightTypeface); textPaint.setTextSize(26f * density); textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setColor(has ? 0xFFFFFFFF : (theme.darkMode ? 0xFF556070 : 0xFFAAAAAA));
            canvas.drawText(String.valueOf(c), x + 12f * density, y + cell - 12f * density, textPaint);
        }
    }

    private void drawGesturesBall(Canvas canvas, int w, int h) {
        if (ballX < 0f || ballY < 0f) {
            ballX = w - 34f * density;
            ballY = h * 0.62f;
        }
        float br = 24f * density;
        if (ballMenuOpen) {
            paint.setColor(0x99000000);
            canvas.drawRect(0, 0, w, h, paint);
            float panelW = Math.min(w - 32f * density, 310f * density);
            float panelH = 260f * density;
            float px = (w - panelW) * 0.5f, py = (h - panelH) * 0.5f;
            paint.setColor(0xF2151B24);
            dstRect.set(px, py, px + panelW, py + panelH);
            canvas.drawRoundRect(dstRect, 16f * density, 16f * density, paint);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.2f * density); paint.setColor(theme.accentColor);
            canvas.drawRoundRect(dstRect, 16f * density, 16f * density, paint);
            paint.setStyle(Paint.Style.FILL);

            textPaint.setTypeface(regularTypeface); textPaint.setTextSize(15f * density);
            textPaint.setColor(theme.accentColor); textPaint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText("Gestures Hub • " + cachedTimeStr + " • " + batteryPct + "%", px + 14f * density, py + 28f * density, textPaint);

            String[] items = {"Start Home", "All Apps", "Flashlight", "Media Play", "Wi-Fi", "Bluetooth", "Battery", "Settings"};
            float gap = 8f * density, cw = (panelW - 28f * density - gap * 3f) / 4f, ch = 82f * density;
            for (int i = 0; i < 8; i++) {
                float bx = px + 14f * density + (i % 4) * (cw + gap);
                float by = py + 44f * density + (i / 4) * (ch + gap);
                ballWidgetRects[i].set(bx, by, bx + cw, by + ch);
                paint.setColor((i == 2 && torchOn) ? theme.accentColor : 0xFF232B38);
                canvas.drawRoundRect(ballWidgetRects[i], 10f * density, 10f * density, paint);
                textPaint.setTextSize(11.5f * density); textPaint.setColor(0xFFFFFFFF); textPaint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(items[i], bx + cw * 0.5f, by + ch * 0.56f, textPaint);
            }
            return;
        }
        // Floating translucent Gesture Ball
        paint.setColor(0x88101620);
        canvas.drawCircle(ballX, ballY, br, paint);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(2f * density); paint.setColor(theme.accentColor);
        canvas.drawCircle(ballX, ballY, br - 2f * density, paint);
        paint.setStyle(Paint.Style.FILL); paint.setColor(0xDDFFFFFF);
        canvas.drawCircle(ballX, ballY, br * 0.36f, paint);
    }

    private String ellipsize(String s, float maxW, Paint p) {
        if (s == null) return "";
        if (p.measureText(s) <= maxW) return s;
        int end = s.length();
        while (end > 1 && p.measureText(s, 0, end) + p.measureText("...") > maxW) end--;
        return s.substring(0, end) + "...";
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (velocityTracker == null) velocityTracker = VelocityTracker.obtain();
        velocityTracker.addMovement(ev);
        float x = ev.getX(), y = ev.getY();
        int action = ev.getActionMasked();

        if (jumpListOpen) { if (action == MotionEvent.ACTION_UP) handleJumpListTap(x, y); return true; }
        if (theme.gesturesBallEnabled && ballMenuOpen) {
            if (action == MotionEvent.ACTION_UP) handleBallMenuTap(x, y);
            return true;
        }
        if (theme.isW10() && (actionCenterOpen || phys[6] > 0.2f)) {
            if (action == MotionEvent.ACTION_UP) handleActionCenterTap(x, y);
            return true;
        }

        switch (action) {
            case MotionEvent.ACTION_DOWN: {
                downX = lastX = x; downY = lastY = y; dragMode = 0; longPressFired = false; ballDragging = false;
                NativeEngine.nativeStopFling(phys[0] < 0.5f ? 0 : 1);
                if (theme.gesturesBallEnabled && Math.hypot(x - ballX, y - ballY) <= 30f * density) {
                    ballDragging = true; return true;
                }
                if (theme.isW10() && y < 46f * density) { dragMode = 4; startTicking(); return true; }

                int page = phys[0] < 0.5f ? 0 : 1;
                float dockTop = theme.isW10() ? (getHeight() - 54f * density) : getHeight();
                if (page == 0 && y < dockTop) {
                    int hit = hitTestTile(x, y);
                    if (editMode && selectedEditTileIdx >= 0) {
                        float vy = y - 36f * density + phys[1];
                        if (unpinBtnRect.contains(x, vy)) {
                            tiles.remove(selectedEditTileIdx); selectedEditTileIdx = -1;
                            if (tiles.isEmpty()) editMode = false;
                            LauncherRepository.saveTiles(getContext(), tiles); solveStartGrid(); invalidate(); return true;
                        }
                        if (resizeBtnRect.contains(x, vy)) {
                            tiles.get(selectedEditTileIdx).cycleSize(theme.isW10());
                            LauncherRepository.saveTiles(getContext(), tiles); solveStartGrid(); invalidate(); return true;
                        }
                    }
                    pressedTileIdx = hit;
                    if (hit >= 0) {
                        TileItem t = tiles.get(hit);
                        float vy = y - 36f * density + phys[1];
                        NativeEngine.nativeSetTilt(((x - t.x) / Math.max(1f, t.w) - 0.5f) * 2f,
                                                   ((vy - t.y) / Math.max(1f, t.h) - 0.5f) * 2f, true);
                        scheduleLongPress(0, hit);
                    }
                } else if (page == 1) {
                    pressedAppIdx = hitTestAppRow(x, y);
                    if (pressedAppIdx >= 0 && appRows.get(pressedAppIdx) instanceof AppItem) scheduleLongPress(1, pressedAppIdx);
                }
                startTicking();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (ballDragging) {
                    ballX = Math.max(24f * density, Math.min(getWidth() - 24f * density, x));
                    ballY = Math.max(48f * density, Math.min(getHeight() - 48f * density, y));
                    invalidate(); return true;
                }
                if (dragMode == 4) {
                    NativeEngine.nativeSetActionCenter(Math.max(0f, Math.min(1f, (y - downY) / (200f * density))), true);
                    invalidate(); return true;
                }
                float dx = x - lastX, dy = y - lastY, totalDx = x - downX, totalDy = y - downY;
                if (dragMode == 0 && (Math.abs(totalDx) > touchSlop || Math.abs(totalDy) > touchSlop)) {
                    cancelPendingLongPress(); NativeEngine.nativeSetTilt(0f, 0f, false);
                    pressedTileIdx = -1; pressedAppIdx = -1;
                    if (editMode && selectedEditTileIdx >= 0 && hitTestTile(downX, downY) == selectedEditTileIdx) dragMode = 3;
                    else if (Math.abs(totalDx) > Math.abs(totalDy) * 1.15f) dragMode = 1;
                    else dragMode = 2;
                }
                if (dragMode == 1) {
                    NativeEngine.nativeSetPageImmediate(phys[0] - dx / Math.max(1f, getWidth()));
                    callback.onPageProgress(phys[0]);
                }
                else if (dragMode == 2) NativeEngine.nativeScrollBy(phys[0] < 0.5f ? 0 : 1, -dy);
                else if (dragMode == 3 && selectedEditTileIdx >= 0) {
                    int targetIdx = hitTestTile(x, y);
                    if (targetIdx >= 0 && targetIdx != selectedEditTileIdx) {
                        TileItem moved = tiles.remove(selectedEditTileIdx);
                        tiles.add(targetIdx, moved); selectedEditTileIdx = targetIdx; solveStartGrid();
                    }
                }
                lastX = x; lastY = y; invalidate(); return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (ballDragging) {
                    ballDragging = false;
                    if (Math.hypot(x - downX, y - downY) < touchSlop) {
                        ballMenuOpen = true;
                    } else {
                        ballX = (x < getWidth() * 0.5f) ? 28f * density : (getWidth() - 28f * density);
                    }
                    invalidate(); return true;
                }
                cancelPendingLongPress(); NativeEngine.nativeSetTilt(0f, 0f, false);
                velocityTracker.computeCurrentVelocity(1000, ViewConfiguration.get(getContext()).getScaledMaximumFlingVelocity());
                float vx = velocityTracker.getXVelocity(), vy = velocityTracker.getYVelocity();
                if (dragMode == 4) {
                    actionCenterOpen = (y - downY) > 70f * density || vy > 400f;
                    NativeEngine.nativeSetActionCenter(actionCenterOpen ? 1f : 0f, false);
                } else if (dragMode == 1) {
                    float target;
                    if (vx < -320f) target = 1f;
                    else if (vx > 320f) target = 0f;
                    else target = phys[0] >= 0.45f ? 1f : 0f;
                    NativeEngine.nativeSetPageTarget(target, -vx);
                } else if (dragMode == 2) {
                    NativeEngine.nativeFling(phys[0] < 0.5f ? 0 : 1, -vy);
                } else if (dragMode == 3) {
                    LauncherRepository.saveTiles(getContext(), tiles);
                } else if (!longPressFired && action == MotionEvent.ACTION_UP) {
                    handleTap(x, y);
                }
                pressedTileIdx = -1; pressedAppIdx = -1; dragMode = 0;
                if (velocityTracker != null) { velocityTracker.recycle(); velocityTracker = null; }
                invalidate(); return true;
            }
        }
        return super.onTouchEvent(ev);
    }

    private void handleBallMenuTap(float x, float y) {
        for (int i = 0; i < 8; i++) {
            if (ballWidgetRects[i].contains(x, y)) {
                ballMenuOpen = false;
                switch (i) {
                    case 0: NativeEngine.nativeSetPageTarget(0f, 0f); break;
                    case 1: NativeEngine.nativeSetPageTarget(1f, 0f); break;
                    case 2: toggleTorch(); break;
                    case 3:
                        try {
                            android.media.AudioManager am = (android.media.AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
                            if (am != null) {
                                am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
                                am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
                            }
                        } catch (Exception ignored) {}
                        break;
                    case 4: LauncherRepository.openSystemSettings(getContext(), Settings.ACTION_WIFI_SETTINGS); break;
                    case 5: LauncherRepository.openSystemSettings(getContext(), Settings.ACTION_BLUETOOTH_SETTINGS); break;
                    case 6: LauncherRepository.openSystemSettings(getContext(), Intent.ACTION_POWER_USAGE_SUMMARY); break;
                    case 7: callback.onOpenSettings(); break;
                }
                invalidate(); return;
            }
        }
        ballMenuOpen = false; invalidate();
    }

    private void handleActionCenterTap(float x, float y) {
        if (acCollapseRect.contains(x, y) || y > Math.min(getHeight() * 0.58f, 360f * density)) {
            actionCenterOpen = false; NativeEngine.nativeSetActionCenter(0f, false); return;
        }
        for (int i = 0; i < 8; i++) {
            if (acTileRects[i].contains(x, y)) {
                switch (i) {
                    case 0: LauncherRepository.openSystemSettings(getContext(), Settings.ACTION_WIFI_SETTINGS); break;
                    case 1: LauncherRepository.openSystemSettings(getContext(), Settings.ACTION_BLUETOOTH_SETTINGS); break;
                    case 2: toggleTorch(); break;
                    case 3: LauncherRepository.openSystemSettings(getContext(), Intent.ACTION_POWER_USAGE_SUMMARY); break;
                    case 4: LauncherRepository.openSystemSettings(getContext(), Settings.ACTION_LOCATION_SOURCE_SETTINGS); break;
                    case 5: LauncherRepository.openSystemSettings(getContext(), Settings.ACTION_DISPLAY_SETTINGS); break;
                    case 6: LauncherRepository.openSystemSettings(getContext(), Settings.ACTION_SOUND_SETTINGS); break;
                    case 7: callback.onOpenSettings(); break;
                }
                return;
            }
        }
    }

    private void scheduleLongPress(final int page, final int idx) {
        cancelPendingLongPress();
        longPressRunnable = () -> {
            longPressFired = true; NativeEngine.nativeSetTilt(0f, 0f, false);
            if (theme.hapticFeedback) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            if (page == 0) { editMode = true; selectedEditTileIdx = idx; invalidate(); }
            else { Object row = appRows.get(idx); if (row instanceof AppItem) showAppContextMenu((AppItem) row); }
        };
        handler.postDelayed(longPressRunnable, 480);
    }

    private void cancelPendingLongPress() {
        if (longPressRunnable != null) { handler.removeCallbacks(longPressRunnable); longPressRunnable = null; }
    }

    private int hitTestTile(float x, float y) {
        float vy = y - 36f * density + phys[1];
        for (int i = 0; i < tiles.size(); i++) {
            TileItem t = tiles.get(i);
            if (x >= t.x && x <= t.x + t.w && vy >= t.y && vy <= t.y + t.h) return i;
        }
        return -1;
    }

    private int hitTestAppRow(float x, float y) {
        if (y < 36f * density + 48f * density) return -1;
        float vy = y - 36f * density + phys[2];
        for (int i = 0; i < appRows.size(); i++) {
            float ry = appRowY.get(i);
            float rh = (appRows.get(i) instanceof Character) ? 42f * density : 54f * density;
            if (vy >= ry && vy <= ry + rh) return i;
        }
        return -1;
    }

    private void handleTap(float x, float y) {
        int page = phys[0] < 0.5f ? 0 : 1;
        if (page == 0) {
            if (theme.isW10()) {
                if (cortanaBarRect.contains(x, y)) { callback.onRequestSearchInput(true); return; }
                if (allAppsPillRect.contains(x, y)) { NativeEngine.nativeSetPageTarget(1f, 0f); return; }
                if (actionTriggerRect.contains(x, y)) { actionCenterOpen = true; NativeEngine.nativeSetActionCenter(1f, false); return; }
            } else {
                float vy = y - 36f * density + phys[1];
                if (arrowToAppsRect.contains(x, vy) && !editMode) { NativeEngine.nativeSetPageTarget(1f, 0f); return; }
            }
            int idx = hitTestTile(x, y);
            if (editMode) {
                if (idx >= 0) selectedEditTileIdx = idx;
                else { editMode = false; selectedEditTileIdx = -1; LauncherRepository.saveTiles(getContext(), tiles); }
                invalidate(); return;
            }
            if (idx >= 0) activateTile(tiles.get(idx));
        } else {
            if (backToStartRect.contains(x, y)) { NativeEngine.nativeSetPageTarget(0f, 0f); return; }
            if (settingsBtnRect.contains(x, y)) { callback.onOpenSettings(); return; }
            if (searchBoxRect.contains(x, y)) { callback.onRequestSearchInput(false); return; }
            int idx = hitTestAppRow(x, y);
            if (idx >= 0) {
                Object row = appRows.get(idx);
                if (row instanceof Character) { jumpListOpen = true; invalidate(); }
                else if (row instanceof AppItem) {
                    AppItem app = (AppItem) row;
                    LauncherRepository.launchApp(getContext(), app.packageName, app.className);
                }
            }
        }
    }

    private void handleJumpListTap(float x, float y) {
        int w = getWidth();
        float pad = 20f * density, gap = 10f * density, cell = (w - pad * 2f - gap * 3f) / 4f, startY = 56f * density;
        String chars = "#abcdefghijklmnopqrstuvwxyz";
        for (int i = 0; i < chars.length(); i++) {
            char c = chars.charAt(i);
            float cx = pad + (i % 4) * (cell + gap), cy = startY + (i / 4) * (cell + gap);
            if (x >= cx && x <= cx + cell && y >= cy && y <= cy + cell) {
                Float offset = sectionOffsets.get(c);
                if (offset != null) {
                    jumpListOpen = false;
                    NativeEngine.nativeScrollTo(1, Math.max(0f, offset - 68f * density), true);
                    invalidate();
                }
                return;
            }
        }
        jumpListOpen = false; invalidate();
    }

    private void activateTile(TileItem t) {
        switch (t.actionType) {
            case "@clock": LauncherRepository.openSystemSettings(getContext(), "android.intent.action.SHOW_ALARMS"); break;
            case "@battery": LauncherRepository.openSystemSettings(getContext(), Intent.ACTION_POWER_USAGE_SUMMARY); break;
            case "@wifi": LauncherRepository.openSystemSettings(getContext(), Settings.ACTION_WIFI_SETTINGS); break;
            case "@bluetooth": LauncherRepository.openSystemSettings(getContext(), Settings.ACTION_BLUETOOTH_SETTINGS); break;
            case "@flashlight": toggleTorch(); break;
            case "@settings": callback.onOpenSettings(); break;
            default: LauncherRepository.launchApp(getContext(), t.packageName, t.className); break;
        }
    }

    private void showAppContextMenu(final AppItem app) {
        String[] options = {"Pin to Start", "App Info", "Uninstall"};
        new AlertDialog.Builder(getContext())
            .setTitle(app.label)
            .setItems(options, (d, which) -> {
                if (which == 0) {
                    TileItem newTile = new TileItem("wm_" + System.currentTimeMillis(), "@app",
                        app.packageName, app.className, app.label, TileItem.SIZE_MEDIUM, 0);
                    newTile.icon = app.icon; newTile.fgIcon = app.fgIcon;
                    tiles.add(newTile); LauncherRepository.saveTiles(getContext(), tiles);
                    solveStartGrid(); NativeEngine.nativeSetPageTarget(0f, 0f);
                    Toast.makeText(getContext(), "Pinned " + app.label + " to Start", Toast.LENGTH_SHORT).show();
                } else if (which == 1) {
                    Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.packageName));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); getContext().startActivity(i);
                } else if (which == 2) {
                    Intent i = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.packageName));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); getContext().startActivity(i);
                }
            }).show();
    }
}
