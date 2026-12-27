package com.wm.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

public final class GitHubUpdater {
    public static final String REPO_API = "https://api.github.com/repos/madh3swaran/WMHome/releases/latest";
    public static final String REPO_RAW_MANIFEST = "https://raw.githubusercontent.com/madh3swaran/WMHome/main/AndroidManifest.xml";
    public static final String REPO_HTML = "https://github.com/madh3swaran/WMHome/releases";
    private static final String PREF_LAST_CHECK = "last_gh_update_check";

    public static void checkAutomaticallyIfNeeded(final Activity activity) {
        SharedPreferences sp = activity.getSharedPreferences(WMTheme.PREFS, Context.MODE_PRIVATE);
        if (!sp.getBoolean("auto_update_check", true)) return;
        long now = System.currentTimeMillis();
        long last = sp.getLong(PREF_LAST_CHECK, 0L);
        if (now - last < 12L * 60L * 60L * 1000L) return;
        sp.edit().putLong(PREF_LAST_CHECK, now).apply();
        checkNow(activity, true);
    }

    public static void checkNow(final Activity activity, final boolean silentIfNoUpdate) {
        if (!silentIfNoUpdate) {
            Toast.makeText(activity, "Checking GitHub for updates...", Toast.LENGTH_SHORT).show();
        }
        new Thread(() -> {
            try {
                PackageInfo pi = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
                String currentName = pi.versionName != null ? pi.versionName : "1.0.0";
                int currentCode = pi.versionCode;

                String latestTag = "";
                String notes = "";
                String apkUrl = "";
                String htmlUrl = REPO_HTML;

                // 1. Try GitHub Releases API
                HttpURLConnection conn = openGet(REPO_API);
                if (conn.getResponseCode() == 200) {
                    String raw = readAll(conn.getInputStream());
                    JSONObject json = new JSONObject(raw);
                    latestTag = json.optString("tag_name", "").replaceAll("^[vV]", "");
                    notes = json.optString("body", "New release available on GitHub.");
                    htmlUrl = json.optString("html_url", REPO_HTML);
                    JSONArray assets = json.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject a = assets.getJSONObject(i);
                            String name = a.optString("name", "").toLowerCase();
                            if (name.endsWith(".apk")) {
                                apkUrl = a.optString("browser_download_url", "");
                                break;
                            }
                        }
                    }
                } else {
                    // 2. Fallback: check AndroidManifest.xml on main branch
                    HttpURLConnection mConn = openGet(REPO_RAW_MANIFEST);
                    if (mConn.getResponseCode() == 200) {
                        String manifest = readAll(mConn.getInputStream());
                        String vName = extractAttr(manifest, "android:versionName");
                        int vCode = parseIntSafe(extractAttr(manifest, "android:versionCode"));
                        if (vCode > currentCode || (!vName.isEmpty() && compareVersions(vName, currentName) > 0)) {
                            latestTag = vName.isEmpty() ? ("Build " + vCode) : vName;
                            notes = "A newer build (Build " + vCode + ") is available on GitHub.";
                        }
                    }
                }

                final boolean newer = !latestTag.isEmpty() && compareVersions(latestTag, currentName) > 0;
                final String fTag = latestTag;
                final String fNotes = notes;
                final String fApkUrl = apkUrl;
                final String fHtmlUrl = htmlUrl;

                new Handler(Looper.getMainLooper()).post(() -> {
                    if (activity.isFinishing()) return;
                    if (newer) {
                        showMiniUpdatePopup(activity, currentName, fTag, fNotes, fApkUrl, fHtmlUrl);
                    } else if (!silentIfNoUpdate) {
                        Toast.makeText(activity, "WM Home v" + currentName + " is up to date", Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                if (!silentIfNoUpdate) {
                    new Handler(Looper.getMainLooper()).post(() ->
                        Toast.makeText(activity, "Update check failed: check internet connection", Toast.LENGTH_SHORT).show()
                    );
                }
            }
        }).start();
    }

    private static void showMiniUpdatePopup(
            final Activity activity, String curVer, String newVer, String notes,
            final String apkUrl, final String htmlUrl) {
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
        title.setText("Update Available • v" + newVer);
        title.setTextSize(17f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(theme.accentColor);
        box.addView(title);

        final TextView msg = new TextView(activity);
        msg.setText("Current: v" + curVer + " → New: v" + newVer + "\n\n" + notes);
        msg.setTextSize(13f);
        msg.setTextColor(theme.fgColor());
        msg.setPadding(0, Math.round(8 * d), 0, Math.round(10 * d));
        box.addView(msg);

        final ProgressBar progress = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setVisibility(View.GONE);
        box.addView(progress);

        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, Math.round(8 * d), 0, 0);

        final Button laterBtn = new Button(activity);
        laterBtn.setText("Later");
        laterBtn.setAllCaps(false);
        laterBtn.setTextColor(theme.fgColor());
        GradientDrawable lBg = new GradientDrawable();
        lBg.setCornerRadius(8 * d);
        lBg.setColor(theme.darkMode ? 0xFF28303D : 0xFFE5E9EF);
        laterBtn.setBackground(lBg);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp1.rightMargin = Math.round(6 * d);
        laterBtn.setLayoutParams(lp1);
        btnRow.addView(laterBtn);

        final Button dlBtn = new Button(activity);
        dlBtn.setText(apkUrl != null && !apkUrl.isEmpty() ? "Download & Install" : "Open Release");
        dlBtn.setAllCaps(false);
        dlBtn.setTextColor(Color.WHITE);
        GradientDrawable dBg = new GradientDrawable();
        dBg.setCornerRadius(8 * d);
        dBg.setColor(theme.accentColor);
        dlBtn.setBackground(dBg);
        dlBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f));
        btnRow.addView(dlBtn);

        box.addView(btnRow);

        final AlertDialog dlg = new AlertDialog.Builder(activity)
            .setView(box)
            .setCancelable(true)
            .create();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        laterBtn.setOnClickListener(v -> dlg.dismiss());
        dlBtn.setOnClickListener(v -> {
            if (apkUrl == null || apkUrl.isEmpty()) {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(htmlUrl));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                activity.startActivity(i);
                dlg.dismiss();
                return;
            }
            dlBtn.setEnabled(false);
            dlBtn.setText("Downloading...");
            progress.setVisibility(View.VISIBLE);
            downloadAndInstallApk(activity, apkUrl, progress, msg, dlBtn, dlg);
        });

        dlg.show();
        if (dlg.getWindow() != null) {
            int maxW = Math.round(Math.min(activity.getResources().getDisplayMetrics().widthPixels * 0.86f, 340 * d));
            dlg.getWindow().setLayout(maxW, LinearLayout.LayoutParams.WRAP_CONTENT);
        }
    }

    private static void downloadAndInstallApk(
            final Activity activity, final String apkUrl, final ProgressBar bar,
            final TextView statusTv, final Button dlBtn, final AlertDialog dlg) {
        new Thread(() -> {
            try {
                HttpURLConnection conn = openGet(apkUrl);
                int total = conn.getContentLength();
                File outFile = new File(activity.getCacheDir(), "WMHome-update.apk");
                try (InputStream is = conn.getInputStream();
                     FileOutputStream fos = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[16384];
                    long downloaded = 0;
                    int n;
                    while ((n = is.read(buf)) > 0) {
                        fos.write(buf, 0, n);
                        downloaded += n;
                        final int pct = total > 0 ? (int) ((downloaded * 100L) / total) : 50;
                        new Handler(Looper.getMainLooper()).post(() -> {
                            bar.setProgress(pct);
                            statusTv.setText("Downloading update... " + pct + "%");
                        });
                    }
                }
                new Handler(Looper.getMainLooper()).post(() -> {
                    dlg.dismiss();
                    installDownloadedApk(activity);
                });
            } catch (Exception e) {
                new Handler(Looper.getMainLooper()).post(() -> {
                    dlBtn.setEnabled(true);
                    dlBtn.setText("Retry Download");
                    statusTv.setText("Download failed. Check connection and try again.");
                });
            }
        }).start();
    }

    private static void installDownloadedApk(Activity activity) {
        if (Build.VERSION.SDK_INT >= 26 && !activity.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(activity, "Please allow 'Install unknown apps' for WM Home", Toast.LENGTH_LONG).show();
            Intent permIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + activity.getPackageName()));
            permIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(permIntent);
            return;
        }
        Uri apkUri = ApkFileProvider.getUpdateApkUri(activity.getPackageName());
        Intent install = new Intent(Intent.ACTION_VIEW);
        install.setDataAndType(apkUri, "application/vnd.android.package-archive");
        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        activity.startActivity(install);
    }

    private static HttpURLConnection openGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(12000);
        conn.setRequestProperty("Accept", "application/vnd.github.v3+json");
        conn.setRequestProperty("User-Agent", "WMHome-Android");
        return conn;
    }

    private static String readAll(InputStream is) throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(is));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line).append('\n');
        br.close();
        return sb.toString();
    }

    private static String extractAttr(String xml, String attr) {
        int idx = xml.indexOf(attr + "=\"");
        if (idx < 0) return "";
        int start = idx + attr.length() + 2;
        int end = xml.indexOf('"', start);
        return end > start ? xml.substring(start, end) : "";
    }

    private static int compareVersions(String a, String b) {
        String[] pa = a.split("\\."), pb = b.split("\\.");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int va = i < pa.length ? parseIntSafe(pa[i]) : 0;
            int vb = i < pb.length ? parseIntSafe(pb[i]) : 0;
            if (va != vb) return Integer.compare(va, vb);
        }
        return 0;
    }

    private static int parseIntSafe(String s) {
        try { return Integer.parseInt(s.replaceAll("[^0-9]", "")); }
        catch (Exception e) { return 0; }
    }
}
