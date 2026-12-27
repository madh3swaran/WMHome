package com.wm.launcher;

import android.graphics.Bitmap;

public final class TileItem {
    public static final int SIZE_SMALL = 1;  // 1x1
    public static final int SIZE_MEDIUM = 2; // 2x2
    public static final int SIZE_WIDE = 3;   // 4x2
    public static final int SIZE_LARGE = 4;  // 4x4 (W10M)

    public String id;
    public String actionType;
    public String packageName;
    public String className;
    public String label;
    public String ellipsizedLabel;
    public float cachedLabelW = -1f;
    public int sizeType;
    public int customColor;
    public Bitmap icon;
    public Bitmap fgIcon;

    public float flipPhase = 0f;
    public boolean showingBack = false;
    public float nextFlipAt = 4.0f;
    public float x, y, w, h;

    public TileItem(String id, String actionType, String packageName, String className, String label, int sizeType, int customColor) {
        this.id = id;
        this.actionType = actionType;
        this.packageName = packageName;
        this.className = className;
        this.label = label;
        this.sizeType = sizeType;
        this.customColor = customColor;
        this.nextFlipAt = 3.2f + (Math.abs(id.hashCode()) % 75) * 0.1f;
    }

    public boolean isLiveCapable() {
        return "@clock".equals(actionType) || "@battery".equals(actionType)
            || "@wifi".equals(actionType) || "@app".equals(actionType);
    }

    public void cycleSize(boolean allowLarge) {
        if (sizeType == SIZE_SMALL) sizeType = SIZE_MEDIUM;
        else if (sizeType == SIZE_MEDIUM) sizeType = SIZE_WIDE;
        else if (sizeType == SIZE_WIDE && allowLarge) sizeType = SIZE_LARGE;
        else sizeType = SIZE_SMALL;
    }
}
