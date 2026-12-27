package com.wm.launcher;

import android.graphics.Bitmap;

public final class AppItem {
    public String label;
    public String ellipsizedLabel;
    public float cachedLabelW = -1f;
    public String packageName;
    public String className;
    public Bitmap icon;
    public Bitmap fgIcon;
    public char sectionChar;

    public AppItem(String label, String packageName, String className, Bitmap icon, Bitmap fgIcon) {
        this.label = label != null ? label : packageName;
        this.packageName = packageName;
        this.className = className;
        this.icon = icon;
        this.fgIcon = fgIcon != null ? fgIcon : icon;
        char c = this.label.isEmpty() ? '#' : Character.toLowerCase(this.label.charAt(0));
        this.sectionChar = (c >= 'a' && c <= 'z') ? c : '#';
    }
}
