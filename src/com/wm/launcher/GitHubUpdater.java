package com.wm.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

public final class GitHubUpdater {
    public static final String GITHUB_USER = "madh3swaran";
    public static final String TELEGRAM_ID = "madh3swaran";
    public static final String REPO_API = "https://api.github.com/repos/madh3swaran/wm-launchers/releases/latest";
    public static final String REPO_HTML = "https://github.com/madh3swaran";
    private static final String PREF_LAST_CHECK = "last_gh_update_check";

    public static void checkAutomaticallyIfNeeded(final Activity activity) {
        SharedPreferences sp = activity.getSharedPreferences(WMTheme.PREFS, Context.MODE_PRIVATE);
        if (!sp.getBoolean("auto_update_check", true)) return;
        long now = System.currentTimeMillis();
        long last = sp.getLong(PREF_LAST_CHECK, 0L);
        if (now - last < 24L * 60L * 60L * 1000L) return;
        sp.edit().putLong(PREF_LAST_CHECK, now).apply();
        checkNow(activity, true);
    }

    public static void checkNow(final Activity activity, final boolean silentIfNoUpdate) {
        new Thread(() -> {
            try {
                URL url = new URL(REPO_API);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                conn.setRequestProperty("Accept", "application/vnd.github.v3+json");
                conn.setRequestProperty("User-Agent", "WMHome-Android");

                int code = conn.getResponseCode();
                if (code != 200) {
                    if (!silentIfNoUpdate) {
                        new Handler(Looper.getMainLooper()).post(() ->
                            Toast.makeText(activity, "You are on the latest version (GitHub status " + code + ")", Toast.LENGTH_SHORT).show()
                        );
                    }
                    return;
                }

                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();

                JSONObject json = new JSONObject(sb.toString());
                String tag = json.optString("tag_name", "").replaceAll("^v", "");
                String body = json.optString("body", "New release available on GitHub.");
                String htmlUrl = json.optString("html_url", REPO_HTML);

                PackageInfo pi = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
                String current = pi.versionName != null ? pi.versionName : "1.0.0";

                boolean newer = !tag.isEmpty() && compareVersions(tag, current) > 0;
                new Handler(Looper.getMainLooper()).post(() -> {
                    if (activity.isFinishing()) return;
                    if (newer) {
                        new AlertDialog.Builder(activity)
                            .setTitle("WM Home Update v" + tag)
                            .setMessage("Current: v" + current + "\nLatest: v" + tag + "\n\n" + body)
                            .setPositiveButton("Download", (d, w) -> {
                                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(htmlUrl));
                                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                activity.startActivity(i);
                            })
                            .setNegativeButton("Later", null)
                            .show();
                    } else if (!silentIfNoUpdate) {
                        Toast.makeText(activity, "WM Home v" + current + " is up to date", Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                if (!silentIfNoUpdate) {
                    new Handler(Looper.getMainLooper()).post(() ->
                        Toast.makeText(activity, "Update check failed: offline or unreachable", Toast.LENGTH_SHORT).show()
                    );
                }
            }
        }).start();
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
