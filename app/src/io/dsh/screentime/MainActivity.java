package io.dsh.screentime;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private Theme theme;
    private ScrollView scrollView;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, Drawable> iconCache = new HashMap<>();

    private TextView caption;
    private TextView total;
    private TextView heroSub;
    private TextView pauseChip;
    private LinearLayout rowsBox;
    private TextView rowsCount;
    private TextView emptyView;
    private HourChartView chart;
    private TextView chartHint;
    private LinearLayout hintCard;
    private TextView hintText;
    private Button hintButton;
    private String lastSignature = "";

    private final Runnable refreshLoop = new Runnable() {
        @Override public void run() {
            try {
                refresh();
            } catch (Throwable error) {
                if (heroSub != null) {
                    heroSub.setText("刷新失败：" + error.getClass().getSimpleName() + " " + error.getMessage());
                }
            }
            handler.postDelayed(this, 5000);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("screen_time", MODE_PRIVATE);
        installCrashLog();
        theme = Theme.of(this);
        try {
            buildUi();
        } catch (Throwable error) {
            showFatal(error);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, 9);
        }
        Watchdog.schedule(this);
        if (prefs.getBoolean("monitor", true) && !MonitorService.RUNNING) {
            handler.postDelayed(new Runnable() {
                @Override public void run() { startMonitor(); }
            }, 700);
        }
    }

    private void installCrashLog() {
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread thread, Throwable error) {
                try {
                    java.io.StringWriter sw = new java.io.StringWriter();
                    error.printStackTrace(new java.io.PrintWriter(sw));
                    String text = sw.toString();
                    prefs.edit().putString("last_crash", text.length() > 2000 ? text.substring(0, 2000) : text).apply();
                } catch (Throwable ignored) {
                    // 记录失败就算了。
                }
                if (previous != null) previous.uncaughtException(thread, error);
            }
        });
        String last = prefs.getString("last_crash", "");
        if (last != null && last.length() > 0) {
            final String first = last.split("\n")[0];
            Toast.makeText(this, "上次崩过：" + first, Toast.LENGTH_LONG).show();
            prefs.edit().putString("last_crash", "").apply();
        }
    }

    private void showFatal(Throwable error) {
        String message = android.util.Log.getStackTraceString(error);
        if (message.length() > 1500) message = message.substring(0, 1500);
        TextView text = new TextView(this);
        text.setText("界面起不来：\n\n" + message);
        text.setTextSize(11);
        text.setTextColor(0xFF333333);
        text.setPadding(dp(16), dp(24), dp(16), dp(24));
        ScrollView box = new ScrollView(this);
        box.addView(text);
        setContentView(box);
    }

    @Override protected void onResume() {
        super.onResume();
        handler.post(refreshLoop);
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refreshLoop);
    }

    private int dp(int value) {
        return Theme.dp(this, value);
    }

    private void buildUi() {
        lastSignature = "";
        ScrollView scroll = new ScrollView(this);
        scrollView = scroll;
        scroll.setBackgroundColor(theme.bg);
        scroll.setFillViewport(true);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(26), dp(20), dp(36));
        scroll.addView(content);

        content.addView(buildHeader());
        caption = text(13, theme.sub);
        caption.setText("每 10 分钟提醒一次今日用量");
        caption.setPadding(0, dp(4), 0, dp(16));
        content.addView(caption);

        content.addView(buildHero());
        content.addView(buildListCard());
        content.addView(buildChartCard());
        content.addView(buildHintCard());

        TextView footer = text(11, theme.sub);
        footer.setText("数据只在本机，应用没有联网权限 · v6.0");
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(26), 0, 0);
        content.addView(footer);

        setContentView(scroll);
    }

    private View buildHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = text(26, theme.text);
        title.setText("屏幕时间");
        title.setTypeface(null, Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView gear = text(14, theme.text);
        gear.setText("设置");
        gear.setPadding(dp(16), dp(9), dp(16), dp(9));
        gear.setBackground(theme.pressable(theme.chipBg, dp(16)));
        gear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent intent = new Intent(MainActivity.this, SettingsActivity.class);
                    startActivity(intent);
                } catch (Throwable t) {
                    Toast.makeText(MainActivity.this, "设置页打不开：" + t.getMessage(), Toast.LENGTH_LONG).show();
                }
            }
        });
        header.addView(gear);
        return header;
    }

    private View buildHero() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(18));
        card.setBackground(theme.card(dp(20)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = text(13, theme.sub);
        label.setText("今日使用");
        top.addView(label, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        pauseChip = text(12, theme.text);
        pauseChip.setText("暂停");
        pauseChip.setPadding(dp(12), dp(6), dp(12), dp(6));
        pauseChip.setBackground(theme.pressable(theme.chipBg, dp(14)));
        pauseChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showPauseDialog(); }
        });
        top.addView(pauseChip);
        card.addView(top);

        total = text(40, theme.text);
        total.setText("—");
        total.setTypeface(null, Typeface.BOLD);
        total.setPadding(0, dp(6), 0, dp(4));
        card.addView(total);

        heroSub = text(12, theme.sub);
        heroSub.setText("正在读取…");
        card.addView(heroSub);
        return card;
    }

    private View buildListCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(12));
        card.setBackground(theme.card(dp(20)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(15, theme.text);
        title.setText("应用排行");
        title.setTypeface(null, Typeface.BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        rowsCount = text(12, theme.sub);
        head.addView(rowsCount);
        card.addView(head);

        rowsBox = new LinearLayout(this);
        rowsBox.setOrientation(LinearLayout.VERTICAL);
        rowsBox.setPadding(0, dp(6), 0, 0);
        card.addView(rowsBox);

        emptyView = text(13, theme.sub);
        emptyView.setText("今天还没有记录");
        emptyView.setPadding(0, dp(16), 0, dp(8));
        emptyView.setVisibility(View.GONE);
        card.addView(emptyView);
        return card;
    }

    private View buildChartCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        card.setBackground(theme.card(dp(20)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(15, theme.text);
        title.setText("今天的分时");
        title.setTypeface(null, Typeface.BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        chartHint = text(12, theme.sub);
        head.addView(chartHint);
        card.addView(head);

        chart = new HourChartView(this, theme);
        FrameLayout holder = new FrameLayout(this);
        holder.setPadding(0, dp(12), 0, 0);
        holder.addView(chart, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(96)));
        card.addView(holder);
        return card;
    }

    private View buildHintCard() {
        hintCard = new LinearLayout(this);
        hintCard.setOrientation(LinearLayout.VERTICAL);
        hintCard.setPadding(dp(18), dp(14), dp(18), dp(14));
        hintCard.setBackground(theme.card(dp(20)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        hintCard.setLayoutParams(lp);

        hintText = text(13, theme.text);
        hintCard.addView(hintText);

        hintButton = new Button(this);
        hintButton.setAllCaps(false);
        hintButton.setTextSize(13);
        hintButton.setTextColor(0xFFFFFFFF);
        hintButton.setBackground(theme.filled(theme.accent, dp(14)));
        hintButton.setPadding(dp(14), dp(6), dp(14), dp(6));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bp.topMargin = dp(10);
        hintButton.setLayoutParams(bp);
        hintCard.addView(hintButton);
        hintCard.setVisibility(View.GONE);
        return hintCard;
    }

    private TextView text(int sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private void refresh() {
        if (theme.dark != Theme.of(this).dark) {
            theme = Theme.of(this);
            buildUi();
        }
        if (!UsageData.hasUsageAccess(this)) {
            total.setText("—");
            heroSub.setText("还没有「使用情况访问」权限");
            rowsBox.removeAllViews();
            emptyView.setVisibility(View.GONE);
            showHint("需要「使用情况访问」才能读取用量", "去开启", new View.OnClickListener() {
                @Override public void onClick(View v) { openUsageAccess(); }
            });
            caption.setText("每 " + UsageData.intervalMinutes(this) + " 分钟提醒一次今日用量");
            return;
        }

        List<UsageData.AppUsage> list = UsageData.today(this);
        long sum = 0;
        for (UsageData.AppUsage item : list) sum += item.millis;
        total.setText(UsageData.fmt(sum));

        String source = UsageData.synced(this) ? "健康使用设备 + 实时" : "系统事件";
        heroSub.setText(source + " · " + timeText(System.currentTimeMillis()));

        String signature = signature(list);
        if (!signature.equals(lastSignature)) {
            lastSignature = signature;
            rebuildRows(list);
        }
        rowsCount.setText(list.isEmpty() ? "" : "共 " + list.size() + " 个");
        emptyView.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);

        chart.setHours(UsageData.hourly(this));
        chartHint.setText("现在 " + hourText());

        updateStatusChip();
        refreshHint();
        caption.setText("每 " + UsageData.intervalMinutes(this) + " 分钟提醒一次今日用量");
    }

    private String signature(List<UsageData.AppUsage> list) {
        StringBuilder sb = new StringBuilder();
        for (UsageData.AppUsage row : list) sb.append(row.label).append(':').append(row.millis).append(';');
        return sb.toString();
    }

    private void rebuildRows(List<UsageData.AppUsage> list) {
        rowsBox.removeAllViews();
        long max = list.isEmpty() ? 1 : list.get(0).millis;
        int count = 0;
        for (UsageData.AppUsage row : list) {
            if (count++ >= 20) break;
            AppRowView view = new AppRowView(this, theme);
            view.bind(row, max, iconOf(row.pkg));
            rowsBox.addView(view);
        }
    }

    private Drawable iconOf(String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        Drawable cached = iconCache.get(pkg);
        if (cached != null) return cached;
        try {
            Drawable d = getPackageManager().getApplicationIcon(pkg);
            iconCache.put(pkg, d);
            return d;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void updateStatusChip() {
        long pausedUntil = UsageData.pausedUntil(this);
        if (System.currentTimeMillis() < pausedUntil) {
            pauseChip.setText("已暂停到 " + timeText(pausedUntil));
        } else {
            pauseChip.setText(MonitorService.RUNNING ? "监控中" : "未监控");
        }
    }

    private void refreshHint() {
        if (!Island.allowed(this)) {
            showHint("悬浮窗没开，提醒只会出现在通知栏", "去开启", new View.OnClickListener() {
                @Override public void onClick(View v) { openOverlay(); }
            });
            return;
        }
        if (!MonitorService.RUNNING) {
            showHint("监控没在跑，不会自动提醒", "开始监控", new View.OnClickListener() {
                @Override public void onClick(View v) { startMonitor(); }
            });
            return;
        }
        hintCard.setVisibility(View.GONE);
    }

    private void showHint(String text, String action, View.OnClickListener listener) {
        hintCard.setVisibility(View.VISIBLE);
        hintText.setText(text);
        hintButton.setText(action);
        hintButton.setOnClickListener(listener);
    }

    private void showPauseDialog() {
        final long now = System.currentTimeMillis();
        Calendar end = Calendar.getInstance();
        end.set(Calendar.HOUR_OF_DAY, 23);
        end.set(Calendar.MINUTE, 59);
        final long dayEnd = end.getTimeInMillis();
        final String[] items = { "暂停 15 分钟", "暂停 1 小时", "暂停到今天结束", "取消暂停" };
        new AlertDialog.Builder(this)
                .setTitle("暂停提醒")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) UsageData.setPausedUntil(MainActivity.this, now + 15 * 60_000L);
                        else if (which == 1) UsageData.setPausedUntil(MainActivity.this, now + 60 * 60_000L);
                        else if (which == 2) UsageData.setPausedUntil(MainActivity.this, dayEnd);
                        else UsageData.setPausedUntil(MainActivity.this, 0L);
                        refresh();
                    }
                })
                .show();
    }

    private void startMonitor() {
        Intent intent = new Intent(this, MonitorService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent);
            else startService(intent);
            prefs.edit().putBoolean("monitor", true).apply();
            refresh();
        } catch (Throwable t) {
            Toast.makeText(this, "起不来：" + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void openUsageAccess() {
        Intent intent = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
        intent.setData(Uri.parse("package:" + getPackageName()));
        try {
            startActivity(intent);
        } catch (Throwable t) {
            startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        }
    }

    private void openOverlay() {
        Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
        try {
            startActivity(intent);
        } catch (Throwable t) {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
        }
    }

    private String timeText(long ms) {
        return new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date(ms));
    }

    private String hourText() {
        Calendar c = Calendar.getInstance();
        return String.format(Locale.CHINA, "%d:00", c.get(Calendar.HOUR_OF_DAY));
    }
}
