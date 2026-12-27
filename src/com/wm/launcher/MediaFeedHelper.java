package com.wm.launcher;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class MediaFeedHelper {
    public static final List<Bitmap> recentPhotos = new ArrayList<>();
    public static final List<String> recentVideos = new ArrayList<>();
    public static final List<String> recentFiles = new ArrayList<>();
    private static int photoIdx = 0, videoIdx = 0, fileIdx = 0;

    public static void loadAsync(final Context ctx, final Runnable onDone) {
        new Thread(() -> {
            List<Bitmap> photos = new ArrayList<>();
            List<String> videos = new ArrayList<>();
            List<String> files = new ArrayList<>();

            // 1. Recent Photos
            try (Cursor c = ctx.getContentResolver().query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    new String[]{MediaStore.Images.Media.DATA},
                    null, null, MediaStore.Images.Media.DATE_ADDED + " DESC")) {
                if (c != null) {
                    int count = 0;
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inSampleSize = 8;
                    while (c.moveToNext() && count < 6) {
                        String path = c.getString(0);
                        if (path != null) {
                            Bitmap b = BitmapFactory.decodeFile(path, opts);
                            if (b != null) {
                                photos.add(Bitmap.createScaledBitmap(b, 180, 180, true));
                                if (b != photos.get(photos.size() - 1)) b.recycle();
                                count++;
                            }
                        }
                    }
                }
            } catch (Exception ignored) {}

            // 2. Recent Videos
            try (Cursor c = ctx.getContentResolver().query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[]{MediaStore.Video.Media.DISPLAY_NAME, MediaStore.Video.Media.DURATION},
                    null, null, MediaStore.Video.Media.DATE_ADDED + " DESC")) {
                if (c != null) {
                    int count = 0;
                    while (c.moveToNext() && count < 6) {
                        String name = c.getString(0);
                        long durMs = c.getLong(1);
                        long sec = Math.max(0, durMs / 1000);
                        String dur = String.format("%d:%02d", sec / 60, sec % 60);
                        if (name != null) {
                            videos.add(name + " (" + dur + ")");
                            count++;
                        }
                    }
                }
            } catch (Exception ignored) {}

            // 3. Recent Files from Download, Documents, apps
            File ext = Environment.getExternalStorageDirectory();
            if (ext != null) {
                for (String sub : new String[]{"Download", "Documents", "apps"}) {
                    File dir = new File(ext, sub);
                    File[] list = dir.listFiles();
                    if (list != null) {
                        Arrays.sort(list, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
                        for (File f : list) {
                            if (f.isFile() && files.size() < 8) {
                                long kb = Math.max(1, f.length() / 1024);
                                String sz = kb >= 1024 ? (kb / 1024 + " MB") : (kb + " KB");
                                files.add(f.getName() + " • " + sz);
                            }
                        }
                    }
                }
            }

            new Handler(Looper.getMainLooper()).post(() -> {
                recentPhotos.clear(); recentPhotos.addAll(photos);
                recentVideos.clear(); recentVideos.addAll(videos);
                recentFiles.clear(); recentFiles.addAll(files);
                if (onDone != null) onDone.run();
            });
        }).start();
    }

    public static Bitmap nextPhoto() {
        if (recentPhotos.isEmpty()) return null;
        photoIdx = (photoIdx + 1) % recentPhotos.size();
        return recentPhotos.get(photoIdx);
    }

    public static Bitmap currentPhoto() {
        if (recentPhotos.isEmpty()) return null;
        return recentPhotos.get(photoIdx % recentPhotos.size());
    }

    public static String nextVideo() {
        if (recentVideos.isEmpty()) return "No recent videos";
        videoIdx = (videoIdx + 1) % recentVideos.size();
        return recentVideos.get(videoIdx);
    }

    public static String currentVideo() {
        if (recentVideos.isEmpty()) return "Tap to open Videos";
        return recentVideos.get(videoIdx % recentVideos.size());
    }

    public static String nextFile() {
        if (recentFiles.isEmpty()) return "No recent files";
        fileIdx = (fileIdx + 1) % recentFiles.size();
        return recentFiles.get(fileIdx);
    }

    public static String currentFile() {
        if (recentFiles.isEmpty()) return "Tap to browse files";
        return recentFiles.get(fileIdx % recentFiles.size());
    }
}
