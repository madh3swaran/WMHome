package com.wm.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.MediaStore;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class LauncherRepository {
    private static final String KEY_TILES = "wm_pinned_tiles_v1";

    public static List<AppItem> loadInstalledApps(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
        mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> infos = pm.queryIntentActivities(mainIntent, 0);
        List<AppItem> list = new ArrayList<>(infos.size());
        String selfPkg = ctx.getPackageName();
        int iconSize = Math.round(48 * ctx.getResources().getDisplayMetrics().density);

        for (ResolveInfo ri : infos) {
            String pkg = ri.activityInfo.packageName;
            if (selfPkg.equals(pkg)) continue;
            String cls = ri.activityInfo.name;
            String label = ri.loadLabel(pm).toString();
            Drawable rawIcon = ri.loadIcon(pm);
            Bitmap bmp = drawableToBitmap(rawIcon, iconSize);
            Bitmap fgBmp = extractForegroundBitmap(rawIcon, iconSize);
            list.add(new AppItem(label, pkg, cls, bmp, fgBmp));
        }

        Collections.sort(list, (a, b) -> {
            if (a.sectionChar == '#' && b.sectionChar != '#') return 1;
            if (a.sectionChar != '#' && b.sectionChar == '#') return -1;
            return a.label.compareToIgnoreCase(b.label);
        });
        return list;
    }

    public static Bitmap extractForegroundBitmap(Drawable d, int size) {
        if (d == null) return null;
        if (android.os.Build.VERSION.SDK_INT >= 26 && d instanceof android.graphics.drawable.AdaptiveIconDrawable) {
            Drawable fg = ((android.graphics.drawable.AdaptiveIconDrawable) d).getForeground();
            if (fg != null) {
                Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(out);
                int pad = -Math.round(size * 0.18f);
                fg.setBounds(pad, pad, size - pad, size - pad);
                fg.draw(c);
                return out;
            }
        }
        return drawableToBitmap(d, size);
    }

    public static Bitmap drawableToBitmap(Drawable d, int size) {
        if (d == null) return null;
        if (d instanceof BitmapDrawable) {
            Bitmap b = ((BitmapDrawable) d).getBitmap();
            if (b != null && b.getWidth() > 0) return Bitmap.createScaledBitmap(b, size, size, true);
        }
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        d.setBounds(0, 0, size, size);
        d.draw(c);
        return bmp;
    }

    public static List<TileItem> loadTiles(Context ctx, List<AppItem> apps) {
        Map<String, AppItem> appMap = new HashMap<>();
        for (AppItem a : apps) {
            appMap.put(a.packageName + "/" + a.className, a);
            if (!appMap.containsKey(a.packageName)) appMap.put(a.packageName, a);
        }

        SharedPreferences sp = ctx.getSharedPreferences(WMTheme.PREFS, Context.MODE_PRIVATE);
        String raw = sp.getString(KEY_TILES, null);
        if (raw != null) {
            try {
                JSONArray arr = new JSONArray(raw);
                List<TileItem> out = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    TileItem t = new TileItem(
                        o.getString("id"), o.getString("action"),
                        o.optString("pkg", ""), o.optString("cls", ""),
                        o.getString("label"), o.getInt("size"), o.optInt("color", 0)
                    );
                    if ("@app".equals(t.actionType)) {
                        AppItem match = appMap.get(t.packageName + "/" + t.className);
                        if (match == null) match = appMap.get(t.packageName);
                        if (match != null) { t.icon = match.icon; t.fgIcon = match.fgIcon; }
                    }
                    out.add(t);
                }
                if (!out.isEmpty()) return out;
            } catch (Exception ignored) {}
        }

        List<TileItem> defaults = buildDefaultTiles(ctx, apps);
        saveTiles(ctx, defaults);
        return defaults;
    }

    public static void saveTiles(Context ctx, List<TileItem> tiles) {
        try {
            JSONArray arr = new JSONArray();
            for (TileItem t : tiles) {
                JSONObject o = new JSONObject();
                o.put("id", t.id); o.put("action", t.actionType);
                o.put("pkg", t.packageName != null ? t.packageName : "");
                o.put("cls", t.className != null ? t.className : "");
                o.put("label", t.label); o.put("size", t.sizeType); o.put("color", t.customColor);
                arr.put(o);
            }
            ctx.getSharedPreferences(WMTheme.PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_TILES, arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    private static AppItem resolveIntentApp(Context ctx, Intent intent, List<AppItem> apps) {
        ResolveInfo ri = ctx.getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
        if (ri != null && ri.activityInfo != null) {
            for (AppItem a : apps) if (a.packageName.equals(ri.activityInfo.packageName)) return a;
        }
        return null;
    }

    private static AppItem findByKeywords(List<AppItem> apps, String... words) {
        for (AppItem a : apps) {
            String low = a.label.toLowerCase(), pkg = a.packageName.toLowerCase();
            for (String w : words) if (low.contains(w) || pkg.contains(w)) return a;
        }
        return null;
    }

    private static TileItem makeAppTile(String id, AppItem app, int size) {
        if (app == null) return null;
        TileItem t = new TileItem(id, "@app", app.packageName, app.className, app.label, size, 0);
        t.icon = app.icon; t.fgIcon = app.fgIcon;
        return t;
    }

    private static List<TileItem> buildDefaultTiles(Context ctx, List<AppItem> apps) {
        List<TileItem> tiles = new ArrayList<>();
        AppItem dialer = resolveIntentApp(ctx, new Intent(Intent.ACTION_DIAL), apps);
        if (dialer == null) dialer = findByKeywords(apps, "phone", "dialer", "contacts");
        TileItem phoneTile = makeAppTile("t_phone", dialer, TileItem.SIZE_MEDIUM);
        if (phoneTile != null) tiles.add(phoneTile);

        AppItem sms = resolveIntentApp(ctx, new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")), apps);
        if (sms == null) sms = findByKeywords(apps, "messag", "sms", "whatsapp");
        TileItem msgTile = makeAppTile("t_msg", sms, TileItem.SIZE_MEDIUM);
        if (msgTile != null) tiles.add(msgTile);

        tiles.add(new TileItem("t_clock", "@clock", "", "", "Clock & Date", TileItem.SIZE_WIDE, 0));

        AppItem cam = resolveIntentApp(ctx, new Intent(MediaStore.ACTION_IMAGE_CAPTURE), apps);
        if (cam == null) cam = findByKeywords(apps, "camera");
        TileItem camTile = makeAppTile("t_cam", cam, TileItem.SIZE_MEDIUM);
        if (camTile != null) tiles.add(camTile);

        AppItem browser = resolveIntentApp(ctx, new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.bing.com")), apps);
        if (browser == null) browser = findByKeywords(apps, "edge", "chrome", "browser", "firefox");
        TileItem brTile = makeAppTile("t_browser", browser, TileItem.SIZE_MEDIUM);
        if (brTile != null) tiles.add(brTile);

        tiles.add(new TileItem("t_wifi", "@wifi", "", "", "Wi-Fi", TileItem.SIZE_SMALL, 0));
        tiles.add(new TileItem("t_bt", "@bluetooth", "", "", "Bluetooth", TileItem.SIZE_SMALL, 0));
        tiles.add(new TileItem("t_torch", "@flashlight", "", "", "Flashlight", TileItem.SIZE_SMALL, 0));
        tiles.add(new TileItem("t_settings", "@settings", "", "", "Settings", TileItem.SIZE_SMALL, 0));
        tiles.add(new TileItem("t_battery", "@battery", "", "", "Battery", TileItem.SIZE_MEDIUM, 0));

        AppItem photos = findByKeywords(apps, "photos", "gallery", "album");
        if (photos != null) tiles.add(makeAppTile("t_photos", photos, TileItem.SIZE_MEDIUM));

        AppItem videos = findByKeywords(apps, "video", "m-player", "vlc", "player", "youtube");
        if (videos != null) tiles.add(makeAppTile("t_videos", videos, TileItem.SIZE_MEDIUM));

        AppItem files = findByKeywords(apps, "files", "mfiles", "explorer", "file manager");
        if (files != null) tiles.add(makeAppTile("t_files", files, TileItem.SIZE_WIDE));

        int added = 0;
        for (AppItem a : apps) {
            if (added >= 3) break;
            boolean already = false;
            for (TileItem t : tiles) if (a.packageName.equals(t.packageName)) { already = true; break; }
            if (!already) { tiles.add(makeAppTile("t_extra_" + added, a, TileItem.SIZE_MEDIUM)); added++; }
        }
        return tiles;
    }

    public static void launchApp(Context ctx, String pkg, String cls) {
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            intent.setComponent(new ComponentName(pkg, cls));
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            ctx.startActivity(intent);
        } catch (Exception e) {
            try {
                Intent fallback = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
                if (fallback != null) { fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(fallback); }
            } catch (Exception ignored) {}
        }
    }

    public static void openSystemSettings(Context ctx, String action) {
        try {
            Intent i = new Intent(action);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception e) {
            try {
                Intent i = new Intent(Settings.ACTION_SETTINGS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(i);
            } catch (Exception ignored) {}
        }
    }
}
