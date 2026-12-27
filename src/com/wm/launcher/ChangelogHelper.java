package com.wm.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class ChangelogHelper {
    private static final String KEY_LAST_VERSION = "last_seen_version_code";

    public static void showIfNeeded(final Activity activity) {
        try {
            PackageInfo pi = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
            int curCode = pi.versionCode;
            String curName = pi.versionName != null ? pi.versionName : "1.0.0";
            SharedPreferences sp = activity.getSharedPreferences(WMTheme.PREFS, Context.MODE_PRIVATE);
            int lastCode = sp.getInt(KEY_LAST_VERSION, 0);

            if (lastCode == 0) {
                sp.edit().putInt(KEY_LAST_VERSION, curCode).apply();
                showCompactPopup(activity, true, curName, curCode);
            } else if (curCode > lastCode) {
                sp.edit().putInt(KEY_LAST_VERSION, curCode).apply();
                showCompactPopup(activity, false, curName, curCode);
            }
        } catch (Exception ignored) {}
    }

    public static void showManual(final Activity activity) {
        try {
            PackageInfo pi = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
            showCompactPopup(activity, false, pi.versionName != null ? pi.versionName : "1.0.0", pi.versionCode);
        } catch (Exception ignored) {}
    }

    private static void showCompactPopup(final Activity activity, boolean firstInstall, String verName, int verCode) {
        WMTheme theme = WMTheme.load(activity);
        float d = activity.getResources().getDisplayMetrics().density;

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(14 * d);
        bg.setColor(theme.darkMode ? 0xFF161C24 : 0xFFFFFFFF);
        bg.setStroke(Math.round(1.2f * d), theme.accentColor);
        box.setBackground(bg);
        int p = Math.round(16 * d);
        box.setPadding(p, p, p, p);

        TextView title = new TextView(activity);
        title.setText(firstInstall
            ? "Welcome to WM Home"
            : "What's New • v" + verName + " (Build " + verCode + ")");
        title.setTextSize(17.5f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(theme.accentColor);
        box.addView(title);

        TextView body = new TextView(activity);
        body.setTextSize(13f);
        body.setLineSpacing(2f * d, 1.1f);
        body.setTextColor(theme.fgColor());
        body.setPadding(0, Math.round(8 * d), 0, Math.round(12 * d));
        if (firstInstall) {
            body.setText(
                "Quick Guide:\n" +
                "• Switch between Windows Phone 8.1 & Windows 10 Mobile in Settings\n" +
                "• Swipe Left for All Apps & A–Z Jump List\n" +
                "• Long-press any Start tile to Unpin, Resize, or Drag\n" +
                "• In W10M mode: Swipe Down for Action Center & use Cortana dock\n\n" +
                "Changelog v" + verName + " (Build " + verCode + "):\n" +
                "• Unified W8.1 + W10M engine, adapted icons & GitHub updates"
            );
        } else {
            body.setText(
                "• Silky-smooth All Apps scrolling & Start ↔ Apps transitions\n" +
                "• Integrated inline Search Bar on All Apps screen\n" +
                "• Permanent Default Home Launcher fix (RoleManager)\n" +
                "• Floating Gestures Ball with quick widgets & Settings hub\n" +
                "• In-app GitHub release download & installer"
            );
        }
        box.addView(body);

        Button ok = new Button(activity);
        ok.setText(firstInstall ? "Get Started" : "Got it");
        ok.setAllCaps(false);
        ok.setTextColor(Color.WHITE);
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setCornerRadius(8 * d);
        btnBg.setColor(theme.accentColor);
        ok.setBackground(btnBg);
        ok.setGravity(Gravity.CENTER);
        box.addView(ok);

        final AlertDialog dlg = new AlertDialog.Builder(activity)
            .setView(box)
            .setCancelable(true)
            .create();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        ok.setOnClickListener(v -> dlg.dismiss());
        dlg.show();
        if (dlg.getWindow() != null) {
            int maxW = Math.round(Math.min(activity.getResources().getDisplayMetrics().widthPixels * 0.86f, 340 * d));
            dlg.getWindow().setLayout(maxW, LinearLayout.LayoutParams.WRAP_CONTENT);
        }
    }
}
