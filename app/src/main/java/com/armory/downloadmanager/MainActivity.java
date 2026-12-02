package com.armory.downloadmanager;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Patterns;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.regex.Matcher;

public class MainActivity extends Activity {
    private static final String[] LABELS = {"Downloads", "Browser", "Live", "Settings"};
    private static final int[] ICONS = {R.drawable.ic_download, R.drawable.ic_browser,
            R.drawable.ic_video, R.drawable.ic_settings};
    private static final int BROWSER = 1;
    private static final int REQUEST_STORAGE = 2;

    private final Page[] pages = new Page[LABELS.length];
    private final TextView[] tabs = new TextView[LABELS.length];
    private final Handler handler = new Handler(Looper.getMainLooper());
    private FrameLayout content;
    private int current;
    private Bundle browserState;

    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            pages[current].refresh();
            offerBatterySetting();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Accent.apply(this);
        if (saved != null) browserState = saved.getBundle("browser");
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout nav = Ui.row(this);
        nav.setBackgroundColor(0xFF12161D);
        for (int i = 0; i < LABELS.length; i++) {
            int index = i;
            TextView tab = Ui.text(this, LABELS[i], 10, Ui.MUTED, false);
            tab.setGravity(Gravity.CENTER);
            tab.setSingleLine(true);
            tab.setCompoundDrawablesWithIntrinsicBounds(0, ICONS[i], 0, 0);
            tab.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            tab.setClickable(true);
            tab.setFocusable(true);
            tab.setOnClickListener(v -> select(index));
            tabs[i] = tab;
            nav.addView(tab, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        root.addView(nav);
        setContentView(root);
        select(saved == null ? 0 : saved.getInt("tab"));

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 1);
        } else if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT < 29
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            // Android 6 to 9 need permission to save into the shared Download folder.
            requestPermissions(new String[] {Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.READ_EXTERNAL_STORAGE}, REQUEST_STORAGE);
        }
        if (saved == null) handleShare(getIntent());
    }

    private Page page(int index) {
        if (pages[index] == null) {
            switch (index) {
                case 0: pages[index] = new DownloadsPage(this); break;
                case 1: pages[index] = new BrowserPage(this, browserState); break;
                case 2: pages[index] = new LivePage(this); break;
                default: pages[index] = new SettingsPage(this); break;
            }
            content.addView(pages[index].view(), new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        return pages[index];
    }

    void select(int index) {
        current = index;
        page(index);
        for (int i = 0; i < pages.length; i++) {
            if (pages[i] != null) pages[i].view().setVisibility(i == index ? View.VISIBLE : View.GONE);
            int color = i == index ? Ui.ACCENT : Ui.MUTED;
            tabs[i].setTextColor(color);
            if (tabs[i].getCompoundDrawables()[1] != null) {
                tabs[i].getCompoundDrawables()[1].mutate().setTint(color);
            }
        }
        pages[index].refresh();
    }

    /** The browser, or null if it has not been opened or was closed to save memory. */
    BrowserPage browser() {
        return (BrowserPage) pages[BROWSER];
    }

    /** Asked once, the first time a download is running. */
    private void offerBatterySetting() {
        ArmoryApp app = ArmoryApp.of(this);
        if (app.prefs().batteryAsked() || !app.engine().isBusy() || Battery.unrestricted(this)
                || !hasWindowFocus()) {
            return;
        }
        app.prefs().batteryAsked(true);
        Battery.explain(this);
    }

    private void handleShare(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return;
        String shared = intent.getStringExtra(Intent.EXTRA_TEXT);
        if (shared == null) return;
        Matcher m = Patterns.WEB_URL.matcher(shared);
        if (m.find()) AddDialog.show(this, m.group(), "", "", "", "");
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleShare(intent);
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == 1 && Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT < 29
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.READ_EXTERNAL_STORAGE}, REQUEST_STORAGE);
        } else if (request == REQUEST_STORAGE && results.length > 0
                && results[0] != PackageManager.PERMISSION_GRANTED) {
            Ui.toast(this, "Armory needs Storage access to save files into Download/Armory");
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", current);
        if (pages[BROWSER] != null) {
            browserState = new Bundle();
            ((BrowserPage) pages[BROWSER]).save(browserState);
        }
        if (browserState != null) out.putBundle("browser", browserState);
    }

    @Override
    protected void onStart() {
        super.onStart();
        // Rebuilds the browser if it was closed to save memory.
        if (pages[current] == null) select(current);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pages[BROWSER] != null) browser().resume();
        handler.post(refresh);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresh);
        if (pages[BROWSER] != null) browser().pause();
        super.onPause();
    }

    @Override
    protected void onStop() {
        // A hidden web page costs a lot of memory. It is closed while another tab is
        // in use or downloads are running, and reopened where it was.
        if (pages[BROWSER] != null && browser().canRelease()
                && (current != BROWSER || ArmoryApp.of(this).engine().isBusy())) {
            browserState = new Bundle();
            browser().save(browserState);
            content.removeView(pages[BROWSER].view());
            browser().destroy();
            pages[BROWSER] = null;
        }
        super.onStop();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (pages[current].back()) return;
        if (current != 0) select(0);
        else moveTaskToBack(true);
    }

    @Override
    protected void onDestroy() {
        if (pages[BROWSER] != null) browser().destroy();
        super.onDestroy();
    }
}
