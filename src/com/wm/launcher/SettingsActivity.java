package com.wm.launcher;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public final class SettingsActivity extends Activity {
    private static final int REQ_PICK_WALLPAPER = 2001;
    private WMTheme theme;
    private float d;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        theme = WMTheme.load(this);
        d = getResources().getDisplayMetrics().density;
        buildUi();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_WALLPAPER && resultCode == RESULT_OK && data != null && data.getData() != null) {
            try (InputStream is = getContentResolver().openInputStream(data.getData());
                 FileOutputStream fos = new FileOutputStream(new File(getFilesDir(), "custom_wallpaper.jpg"))) {
                byte[] buf = new byte[16384];
                int n;
                while (is != null && (n = is.read(buf)) > 0) fos.write(buf, 0, n);
                theme.wallpaperMode = WMTheme.WALLPAPER_CUSTOM;
                theme.save(this);
                Toast.makeText(this, "Custom wallpaper applied", Toast.LENGTH_SHORT).show();
                recreate();
            } catch (Exception e) {
                Toast.makeText(this, "Failed to load wallpaper", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void buildUi() {
        int pad = Math.round(16 * d);
        int bg = theme.darkMode ? 0xFF10141A : 0xFFF3F5F8;

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(bg);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, Math.round(40 * d), pad, Math.round(28 * d));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("Settings");
        title.setTextSize(30);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(theme.fgColor());
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("WM Home • " + (theme.isW10() ? "Windows 10 Mobile / 10X" : "Windows Phone 8.1 Metro"));
        subtitle.setTextSize(13.5f);
        subtitle.setTextColor(theme.subFgColor());
        subtitle.setPadding(0, Math.round(2 * d), 0, Math.round(14 * d));
        root.addView(subtitle);

        // Card 0: Launcher Experience Switcher (W8.1 <-> W10)
        LinearLayout cMode = addCard(root, "Launcher Experience (W8.1 / W10)");
        addLabel(cMode, "Switch between Windows Phone 8.1 Metro and Windows 10 Mobile / 10X:");
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        addModeButton(modeRow, "Windows Phone 8.1", !theme.isW10(), v -> {
            theme.switchModePreset(this, WMTheme.MODE_WP81);
            recreate();
        });
        addModeButton(modeRow, "Windows 10 Mobile", theme.isW10(), v -> {
            theme.switchModePreset(this, WMTheme.MODE_W10M);
            recreate();
        });
        cMode.addView(modeRow);

        // Card 1: Personalization & Colors
        LinearLayout c1 = addCard(root, "Personalization & Accent");
        addSwitch(c1, "Dark theme (OLED Black)", theme.darkMode, checked -> { theme.darkMode = checked; theme.save(this); recreate(); });
        GridLayout colorGrid = new GridLayout(this);
        colorGrid.setColumnCount(6);
        int cell = Math.round(40 * d), margin = Math.round(4 * d);
        for (int c : WMTheme.ACCENT_COLORS) {
            View swatch = new View(this);
            GradientDrawable gd = new GradientDrawable();
            gd.setColor(c); gd.setCornerRadius(6 * d);
            if (c == theme.accentColor) gd.setStroke(Math.round(2.5f * d), theme.fgColor());
            swatch.setBackground(gd);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = cell; lp.height = cell; lp.setMargins(margin, margin, margin, margin);
            swatch.setLayoutParams(lp);
            swatch.setOnClickListener(v -> { theme.accentColor = c; theme.save(this); recreate(); });
            colorGrid.addView(swatch);
        }
        c1.addView(colorGrid);

        // Card 2: Icons & Icon Pack
        LinearLayout cIcon = addCard(root, "Icons & Icon Pack");
        String[] iconModes = {"Original / Adaptive Icons", "Monochrome Minimal"};
        for (int i = 0; i < iconModes.length; i++) {
            final int mode = i;
            addActionRow(cIcon, (theme.iconPackMode == mode ? "● " : "○ ") + iconModes[i], v -> {
                theme.iconPackMode = mode; theme.save(this); recreate();
            });
        }
        addActionRow(cIcon, "Browse Installed Icon Packs...", v -> showExternalIconPacks());

        // Card 3: Wallpaper
        LinearLayout cWp = addCard(root, "Wallpaper");
        String[] wpNames = {"Solid Background", "System Wallpaper", "Custom Gallery Image", "Fluent Blue Gradient", "Sunset Gradient", "Aurora Gradient"};
        for (int i = 0; i < wpNames.length; i++) {
            final int mode = i;
            addActionRow(cWp, (theme.wallpaperMode == mode ? "● " : "○ ") + wpNames[i], v -> {
                if (mode == WMTheme.WALLPAPER_CUSTOM && !new File(getFilesDir(), "custom_wallpaper.jpg").exists()) pickWallpaperFromGallery();
                else { theme.wallpaperMode = mode; theme.save(this); recreate(); }
            });
        }
        addActionRow(cWp, "Choose Image from Gallery...", v -> pickWallpaperFromGallery());
        addSwitch(cWp, "Tiles overlap wallpaper (translucent)", theme.wallpaperOverlap, checked -> { theme.wallpaperOverlap = checked; theme.save(this); });
        addSwitch(cWp, "Wallpaper parallax scroll", theme.wallpaperParallax, checked -> { theme.wallpaperParallax = checked; theme.save(this); });
        addSlider(cWp, "Tile Opacity (Background only)", 50, 255, theme.tileAlpha, p -> { theme.tileAlpha = p; theme.save(this); });
        addSlider(cWp, "Wallpaper Dimming", 0, 200, theme.wallpaperDim, p -> { theme.wallpaperDim = p; theme.save(this); });

        // Card 4: Animations & Start Layout (1x default)
        LinearLayout cAnim = addCard(root, "Animations & Start Layout");
        addLabel(cAnim, "Transition Speed (Current: " + theme.animSpeed + "x)");
        LinearLayout speedRow = new LinearLayout(this);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);
        float[] speeds = {0.5f, 1.0f, 1.5f, 2.0f};
        for (final float spVal : speeds) {
            Button b = new Button(this);
            b.setText(spVal == 1.0f ? "1x" : (spVal + "x"));
            b.setAllCaps(false); b.setTextColor(Color.WHITE);
            GradientDrawable bgBtn = new GradientDrawable();
            bgBtn.setCornerRadius(6 * d);
            bgBtn.setColor(Math.abs(theme.animSpeed - spVal) < 0.05f ? theme.accentColor : 0xFF2D3542);
            b.setBackground(bgBtn);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(Math.round(3 * d), Math.round(4 * d), Math.round(3 * d), Math.round(8 * d));
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> { theme.animSpeed = spVal; theme.save(this); recreate(); });
            speedRow.addView(b);
        }
        cAnim.addView(speedRow);

        addSwitch(cAnim, "Live Tile 3D flip animations", theme.liveTileFlip, checked -> { theme.liveTileFlip = checked; theme.save(this); });
        addSwitch(cAnim, "Gestures Ball (Floating Widgets & Quick Hub)", theme.gesturesBallEnabled, checked -> { theme.gesturesBallEnabled = checked; theme.save(this); });
        addSwitch(cAnim, "Show more Tiles (6-column grid)", theme.columns == 6, checked -> { theme.columns = checked ? 6 : 4; theme.save(this); });
        addSwitch(cAnim, "Show tile labels", theme.showTileLabels, checked -> { theme.showTileLabels = checked; theme.save(this); });
        addSwitch(cAnim, "Haptic touch feedback", theme.hapticFeedback, checked -> { theme.hapticFeedback = checked; theme.save(this); });
        addSlider(cAnim, "Tile Gap (dp)", 2, 16, theme.tileGapDp, p -> { theme.tileGapDp = p; theme.save(this); });
        addSlider(cAnim, "Tile Corner Radius (dp)", 0, 14, theme.tileRadiusDp, p -> { theme.tileRadiusDp = p; theme.save(this); });

        // Card 5: System & Updates
        LinearLayout cSys = addCard(root, "System & Updates");
        addSwitch(cSys, "Auto-check updates via GitHub", theme.autoUpdateCheck, checked -> { theme.autoUpdateCheck = checked; theme.save(this); });
        addActionRow(cSys, "Check for Updates (GitHub)", v -> GitHubUpdater.checkNow(this, false));
        addActionRow(cSys, "Grant All App Permissions", v -> requestAllPermissionsNow());
        addActionRow(cSys, "Set as Default Home Launcher", v -> {
            if (Build.VERSION.SDK_INT >= 29) {
                try {
                    android.app.role.RoleManager rm = (android.app.role.RoleManager) getSystemService(ROLE_SERVICE);
                    if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)) {
                        startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME), 3002);
                        return;
                    }
                } catch (Exception ignored) {}
            }
            try { startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); }
            catch (Exception e) { Toast.makeText(this, "Open Settings > Apps > Default apps > Home app", Toast.LENGTH_LONG).show(); }
        });
        addActionRow(cSys, "Reset Start Screen Tiles", v -> {
            getSharedPreferences(WMTheme.PREFS, MODE_PRIVATE).edit().remove("wm_pinned_tiles_v1").apply();
            Toast.makeText(this, "Start tiles reset", Toast.LENGTH_SHORT).show();
        });

        // Card 6: Modern Developer Profile, Source & License
        LinearLayout cDev = addCard(root, "Developer, Source & License");
        LinearLayout profileRow = new LinearLayout(this);
        profileRow.setOrientation(LinearLayout.HORIZONTAL);
        profileRow.setGravity(Gravity.CENTER_VERTICAL);
        profileRow.setPadding(0, Math.round(4 * d), 0, Math.round(10 * d));

        TextView avatar = new TextView(this);
        avatar.setText("M"); avatar.setTextSize(20);
        avatar.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        avatar.setTextColor(Color.WHITE); avatar.setGravity(Gravity.CENTER);
        GradientDrawable avBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{theme.accentColor, WMTheme.darken(theme.accentColor, 0.5f)});
        avBg.setShape(GradientDrawable.OVAL); avatar.setBackground(avBg);
        int avS = Math.round(46 * d);
        profileRow.addView(avatar, new LinearLayout.LayoutParams(avS, avS));

        LinearLayout infoCol = new LinearLayout(this);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        infoCol.setPadding(Math.round(12 * d), 0, 0, 0);
        TextView devName = new TextView(this);
        devName.setText("madh3swaran"); devName.setTextSize(17);
        devName.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        devName.setTextColor(theme.fgColor()); infoCol.addView(devName);
        TextView devSub = new TextView(this);
        devSub.setText("Developer • Inspired by Windows Phone 8.1 & Windows 10 Mobile");
        devSub.setTextSize(12f); devSub.setTextColor(theme.subFgColor()); infoCol.addView(devSub);
        profileRow.addView(infoCol);
        cDev.addView(profileRow);

        LinearLayout iconLinkRow = new LinearLayout(this);
        iconLinkRow.setOrientation(LinearLayout.HORIZONTAL);
        iconLinkRow.setGravity(Gravity.START);
        iconLinkRow.setPadding(0, Math.round(2 * d), 0, Math.round(10 * d));
        addSocialIconButton(iconLinkRow, true, v -> openUrl("https://t.me/madh3swaran"));
        addSocialIconButton(iconLinkRow, false, v -> openUrl("https://github.com/madh3swaran"));
        cDev.addView(iconLinkRow);

        addActionRow(cDev, "Source Code: github.com/madh3swaran", v -> openUrl("https://github.com/madh3swaran"));
        addActionRow(cDev, "License: MIT License (View)", v -> showLicenseDialog());
        addActionRow(cDev, "View Changelog & Quick Guide", v -> ChangelogHelper.showManual(this));

        String verStr = "WM Home";
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            verStr = "WM Home v" + pi.versionName + " (Build " + pi.versionCode + ") • C++17 Native Engine";
        } catch (Exception ignored) {}
        addLabel(cDev, verStr);

        setContentView(scroll);
    }

    private void addModeButton(LinearLayout row, String text, boolean selected, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text); b.setAllCaps(false); b.setTextColor(Color.WHITE); b.setTextSize(13.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(8 * d);
        bg.setColor(selected ? theme.accentColor : 0xFF2D3542);
        b.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(Math.round(3 * d), Math.round(4 * d), Math.round(3 * d), Math.round(4 * d));
        b.setLayoutParams(lp);
        b.setOnClickListener(listener);
        row.addView(b);
    }

    private void showExternalIconPacks() {
        Intent i = new Intent("org.adw.launcher.THEMES");
        List<ResolveInfo> list = getPackageManager().queryIntentActivities(i, 0);
        if (list.isEmpty()) { Toast.makeText(this, "No external Android icon packs installed", Toast.LENGTH_SHORT).show(); return; }
        String[] names = new String[list.size()];
        for (int k = 0; k < list.size(); k++) names[k] = list.get(k).loadLabel(getPackageManager()).toString();
        new AlertDialog.Builder(this).setTitle("Select Icon Pack").setItems(names, (d1, which) -> {
            theme.externalIconPack = list.get(which).activityInfo.packageName;
            theme.iconPackMode = WMTheme.ICON_ORIGINAL; theme.save(this);
            Toast.makeText(this, "Selected: " + names[which], Toast.LENGTH_SHORT).show();
        }).show();
    }

    private void showLicenseDialog() {
        new AlertDialog.Builder(this)
            .setTitle("MIT License")
            .setMessage("Copyright (c) 2026 madh3swaran\n\n" +
                "Permission is hereby granted, free of charge, to any person obtaining a copy " +
                "of this software and associated documentation files, to deal in the Software " +
                "without restriction, including without limitation the rights to use, copy, modify, " +
                "merge, publish, distribute, sublicense, and/or sell copies of the Software.\n\n" +
                "Inspired by Microsoft Windows Phone 8.1 Metro UI & Windows 10 Mobile / 10X.")
            .setPositiveButton("Close", null).show();
    }

    private LinearLayout addCard(LinearLayout root, String heading) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(12 * d);
        bg.setColor(theme.darkMode ? 0xFF1A1F28 : 0xFFFFFFFF);
        bg.setStroke(Math.round(1 * d), theme.darkMode ? 0xFF2B3340 : 0xFFE0E4EA);
        card.setBackground(bg);
        int p = Math.round(14 * d); card.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(12 * d);
        card.setLayoutParams(lp);

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(0, 0, 0, Math.round(8 * d));
        headerRow.addView(createIconBadge(heading, theme.accentColor));

        TextView h = new TextView(this);
        h.setText(heading); h.setTextSize(16.5f);
        h.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        h.setTextColor(theme.accentColor);
        h.setPadding(Math.round(10 * d), 0, 0, 0);
        headerRow.addView(h);
        card.addView(headerRow);
        root.addView(card);
        return card;
    }

    private View createIconBadge(final String key, final int color) {
        View v = new View(this) {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                float w = getWidth(), h = getHeight(), cx = w * 0.5f, cy = h * 0.5f, r = w * 0.28f;
                p.setStyle(Paint.Style.FILL); p.setColor((color & 0x00FFFFFF) | 0x28000000);
                c.drawRoundRect(new RectF(0, 0, w, h), 6 * d, 6 * d, p);
                p.setColor(color); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.8f * d);
                String k = key.toLowerCase();
                if (k.contains("experience") || k.contains("icon")) {
                    c.drawRect(cx - r, cy - r, cx - r * 0.15f, cy - r * 0.15f, p);
                    c.drawRect(cx + r * 0.15f, cy - r, cx + r, cy - r * 0.15f, p);
                    c.drawRect(cx - r, cy + r * 0.15f, cx + r, cy + r, p);
                } else if (k.contains("wall")) {
                    c.drawRect(cx - r, cy - r * 0.75f, cx + r, cy + r * 0.75f, p);
                    c.drawLine(cx - r * 0.7f, cy + r * 0.45f, cx, cy - r * 0.2f, p);
                    c.drawLine(cx, cy - r * 0.2f, cx + r * 0.7f, cy + r * 0.45f, p);
                } else if (k.contains("anim")) {
                    c.drawCircle(cx, cy, r * 0.85f, p);
                    c.drawLine(cx - r * 0.25f, cy - r * 0.4f, cx + r * 0.4f, cy, p);
                    c.drawLine(cx + r * 0.4f, cy, cx - r * 0.25f, cy + r * 0.4f, p);
                } else if (k.contains("sys")) {
                    c.drawCircle(cx, cy, r * 0.55f, p);
                } else {
                    c.drawCircle(cx, cy, r * 0.8f, p);
                    c.drawCircle(cx, cy, r * 0.35f, p);
                }
            }
        };
        int s = Math.round(28 * d);
        v.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        return v;
    }

    private void pickWallpaperFromGallery() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("image/*");
        startActivityForResult(i, REQ_PICK_WALLPAPER);
    }

    private void requestAllPermissionsNow() {
        List<String> perms = new ArrayList<>();
        perms.add(Manifest.permission.CAMERA);
        if (Build.VERSION.SDK_INT >= 33) { perms.add(Manifest.permission.READ_MEDIA_IMAGES); perms.add(Manifest.permission.POST_NOTIFICATIONS); }
        else perms.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        requestPermissions(perms.toArray(new String[0]), 3001);
        Toast.makeText(this, "Requested all runtime permissions", Toast.LENGTH_SHORT).show();
    }

    private void openUrl(String url) {
        try { Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url)); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); }
        catch (Exception ignored) {}
    }

    private interface BoolCb { void onChange(boolean checked); }
    private interface IntCb { void onChange(int val); }

    private void addSwitch(LinearLayout card, String label, boolean checked, final BoolCb cb) {
        Switch sw = new Switch(this);
        sw.setText(label); sw.setTextColor(theme.fgColor()); sw.setTextSize(14.5f);
        sw.setChecked(checked); sw.setPadding(0, Math.round(6 * d), 0, Math.round(6 * d));
        sw.setOnCheckedChangeListener((v, isChecked) -> cb.onChange(isChecked));
        card.addView(sw);
    }

    private void addSlider(LinearLayout card, String label, final int min, int max, int cur, final IntCb cb) {
        addLabel(card, label + ": " + cur);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min); sb.setProgress(Math.max(0, cur - min));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) { if (fromUser) cb.onChange(min + progress); }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        card.addView(sb);
    }

    private void addLabel(LinearLayout card, String text) {
        TextView tv = new TextView(this);
        tv.setText(text); tv.setTextSize(13.5f); tv.setTextColor(theme.subFgColor());
        tv.setPadding(0, Math.round(6 * d), 0, Math.round(4 * d));
        card.addView(tv);
    }

    private void addSocialIconButton(LinearLayout row, final boolean isTelegram, View.OnClickListener listener) {
        View btn = new View(this) {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                float w = getWidth(), h = getHeight(), cx = w * 0.5f, cy = h * 0.5f, r = w * 0.28f;
                p.setStyle(Paint.Style.FILL);
                p.setColor(isTelegram ? 0xFF0088CC : 0xFF24292E);
                c.drawCircle(cx, cy, w * 0.46f, p);
                p.setColor(Color.WHITE);
                if (isTelegram) {
                    android.graphics.Path path = new android.graphics.Path();
                    path.moveTo(cx - r * 0.9f, cy + r * 0.05f);
                    path.lineTo(cx + r * 0.85f, cy - r * 0.7f);
                    path.lineTo(cx + r * 0.45f, cy + r * 0.8f);
                    path.lineTo(cx - r * 0.1f, cy + r * 0.3f);
                    path.close();
                    c.drawPath(path, p);
                } else {
                    c.drawCircle(cx, cy, r * 0.75f, p);
                    p.setColor(0xFF24292E);
                    c.drawCircle(cx, cy + r * 0.2f, r * 0.42f, p);
                    p.setColor(Color.WHITE);
                    c.drawCircle(cx - r * 0.4f, cy - r * 0.55f, r * 0.22f, p);
                    c.drawCircle(cx + r * 0.4f, cy - r * 0.55f, r * 0.22f, p);
                }
            }
        };
        int s = Math.round(46 * d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
        lp.rightMargin = Math.round(14 * d);
        btn.setLayoutParams(lp);
        btn.setOnTouchListener((v, ev) -> {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(70).start();
            else if (ev.getActionMasked() == MotionEvent.ACTION_UP || ev.getActionMasked() == MotionEvent.ACTION_CANCEL) v.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
            return false;
        });
        btn.setOnClickListener(listener);
        row.addView(btn);
    }

    private void addChipButton(LinearLayout row, String text, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text); b.setAllCaps(false); b.setTextColor(Color.WHITE); b.setTextSize(12.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(18 * d); bg.setColor(theme.accentColor); b.setBackground(bg);
        b.setPadding(Math.round(12 * d), Math.round(7 * d), Math.round(12 * d), Math.round(7 * d));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(Math.round(3 * d), 0, Math.round(3 * d), Math.round(8 * d));
        b.setLayoutParams(lp);
        b.setOnTouchListener((v, ev) -> {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(70).start();
            else if (ev.getActionMasked() == MotionEvent.ACTION_UP || ev.getActionMasked() == MotionEvent.ACTION_CANCEL) v.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
            return false;
        });
        b.setOnClickListener(listener);
        row.addView(b);
    }

    private void addActionRow(LinearLayout card, String text, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text); b.setAllCaps(false); b.setTextColor(theme.fgColor()); b.setTextSize(14.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(8 * d); bg.setColor(theme.darkMode ? 0xFF242B36 : 0xFFE9EDF2);
        b.setBackground(bg); b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setPadding(Math.round(12 * d), Math.round(10 * d), Math.round(12 * d), Math.round(10 * d));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(6 * d);
        b.setLayoutParams(lp);
        b.setOnTouchListener((v, ev) -> {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(75).start();
            else if (ev.getActionMasked() == MotionEvent.ACTION_UP || ev.getActionMasked() == MotionEvent.ACTION_CANCEL) v.animate().scaleX(1f).scaleY(1f).setDuration(110).start();
            return false;
        });
        b.setOnClickListener(listener);
        card.addView(b);
    }
}
