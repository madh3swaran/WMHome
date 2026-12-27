package com.wm.launcher;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

public final class MainActivity extends Activity implements WMCanvasView.HostCallback {
    private static final int REQ_PERMS = 1001;
    private static final int REQ_ROLE_HOME = 1002;
    private WMCanvasView wmView;
    private EditText inlineSearchBox;
    private BroadcastReceiver pkgReceiver;
    private BroadcastReceiver statusReceiver;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        configureSystemBars();

        float d = getResources().getDisplayMetrics().density;
        FrameLayout root = new FrameLayout(this);
        wmView = new WMCanvasView(this, this);
        root.addView(wmView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Integrated inline Search Bar for All Apps screen
        inlineSearchBox = new EditText(this);
        inlineSearchBox.setHint("Search apps");
        inlineSearchBox.setHintTextColor(0xFF99A4B4);
        inlineSearchBox.setTextColor(Color.WHITE);
        inlineSearchBox.setTextSize(14.5f);
        inlineSearchBox.setSingleLine(true);
        inlineSearchBox.setBackgroundColor(Color.TRANSPARENT);
        inlineSearchBox.setPadding(Math.round(12 * d), 0, Math.round(12 * d), 0);
        inlineSearchBox.setGravity(Gravity.CENTER_VERTICAL);
        inlineSearchBox.setVisibility(View.GONE);
        inlineSearchBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (wmView != null) wmView.applySearchFilter(s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        FrameLayout.LayoutParams sbLp = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, Math.round(36 * d));
        sbLp.topMargin = Math.round(40 * d);
        sbLp.leftMargin = Math.round(58 * d);
        sbLp.rightMargin = Math.round(58 * d);
        root.addView(inlineSearchBox, sbLp);

        setContentView(root);

        pkgReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (wmView != null) wmView.reloadData();
            }
        };
        IntentFilter pf = new IntentFilter();
        pf.addAction(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(pkgReceiver, pf, Context.RECEIVER_EXPORTED);
        else registerReceiver(pkgReceiver, pf);

        statusReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (wmView != null) { wmView.refreshSystemStatus(); wmView.invalidate(); }
            }
        };
        IntentFilter sf = new IntentFilter();
        sf.addAction(Intent.ACTION_BATTERY_CHANGED);
        sf.addAction(Intent.ACTION_TIME_TICK);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(statusReceiver, sf, Context.RECEIVER_EXPORTED);
        else registerReceiver(statusReceiver, sf);

        requestFirstRunPermissions();
        requestDefaultHomeIfNeeded();
        ChangelogHelper.showIfNeeded(this);
        GitHubUpdater.checkAutomaticallyIfNeeded(this);
    }

    private void requestDefaultHomeIfNeeded() {
        SharedPreferences sp = getSharedPreferences(WMTheme.PREFS, MODE_PRIVATE);
        if (sp.getBoolean("default_home_prompted", false)) return;
        sp.edit().putBoolean("default_home_prompted", true).apply();
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                RoleManager rm = (RoleManager) getSystemService(Context.ROLE_SERVICE);
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), REQ_ROLE_HOME);
                }
            } catch (Exception ignored) {}
        }
    }

    private void requestFirstRunPermissions() {
        SharedPreferences sp = getSharedPreferences(WMTheme.PREFS, MODE_PRIVATE);
        if (sp.getBoolean("first_run_perms_done", false)) return;
        sp.edit().putBoolean("first_run_perms_done", true).apply();

        List<String> needed = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) needed.add(Manifest.permission.CAMERA);
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED) needed.add(Manifest.permission.READ_MEDIA_IMAGES);
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) needed.add(Manifest.permission.POST_NOTIFICATIONS);
        } else {
            if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) needed.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        }
        if (!needed.isEmpty()) requestPermissions(needed.toArray(new String[0]), REQ_PERMS);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMS && wmView != null) wmView.reloadTheme();
    }

    private void configureSystemBars() {
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.BLACK);
        if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);
        else w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (wmView != null) { wmView.reloadTheme(); wmView.refreshSystemStatus(); wmView.startTicking(); }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (wmView != null) wmView.stopTicking();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try { unregisterReceiver(pkgReceiver); } catch (Exception ignored) {}
        try { unregisterReceiver(statusReceiver); } catch (Exception ignored) {}
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (wmView != null) {
            NativeEngine.nativeSetActionCenter(0f, false);
            NativeEngine.nativeSetPageTarget(0f, 0f);
            NativeEngine.nativeScrollTo(0, 0f, true);
            wmView.invalidate();
        }
    }

    @Override
    public void onBackPressed() {
        if (inlineSearchBox != null && inlineSearchBox.hasFocus() && inlineSearchBox.getText().length() > 0) {
            inlineSearchBox.setText("");
            return;
        }
        if (wmView != null && wmView.handleBackPressed()) return;
    }

    @Override
    public void onPageProgress(float pageX) {
        if (inlineSearchBox == null) return;
        if (pageX >= 0.92f) {
            if (inlineSearchBox.getVisibility() != View.VISIBLE) {
                WMTheme t = WMTheme.load(this);
                inlineSearchBox.setTextColor(t.fgColor());
                inlineSearchBox.setVisibility(View.VISIBLE);
            }
        } else {
            if (inlineSearchBox.getVisibility() == View.VISIBLE) {
                inlineSearchBox.setVisibility(View.GONE);
                inlineSearchBox.clearFocus();
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.hideSoftInputFromWindow(inlineSearchBox.getWindowToken(), 0);
            }
        }
    }

    @Override
    public void onOpenSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    @Override
    public void onRequestSearchInput(final boolean cortanaMode) {
        if (!cortanaMode && inlineSearchBox != null) {
            inlineSearchBox.setVisibility(View.VISIBLE);
            inlineSearchBox.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(inlineSearchBox, InputMethodManager.SHOW_IMPLICIT);
            return;
        }
        final EditText input = new EditText(this);
        input.setHint("Search apps or the web...");
        input.setText(wmView.getSearchQuery());
        input.setSelection(input.getText().length());
        input.setSingleLine(true);

        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { wmView.applySearchFilter(s.toString()); }
            @Override public void afterTextChanged(Editable s) {}
        });

        new AlertDialog.Builder(this)
            .setTitle("Cortana Search")
            .setView(input)
            .setPositiveButton("Show Apps", (d, w) -> NativeEngine.nativeSetPageTarget(1f, 0f))
            .setNeutralButton("Web Search", (d, w) -> {
                String q = input.getText().toString().trim();
                if (!q.isEmpty()) {
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.bing.com/search?q=" + Uri.encode(q)));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i);
                }
            })
            .setNegativeButton("Clear", (d, w) -> wmView.applySearchFilter(""))
            .show();
    }
}
