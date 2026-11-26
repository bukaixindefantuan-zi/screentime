package io.dsh.screentime;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 独立的设置页：间隔、忽略名单、权限、测试、诊断。 */
public class SettingsActivity extends Activity {

    private Theme theme;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView intervalValue;
    private TextView islandValue;
    private TextView ignoreValue;
    private TextView accessValue;
    private TextView overlayValue;
    private TextView batteryValue;
    private TextView monitorValue;
    private TextView debugView;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        theme = Theme.of(this);
        prefs = getSharedPreferences("screen_time", MODE_PRIVATE);
        buildUi();
        Watchdog.schedule(this);
        if (prefs.getBoolean("monitor", true) && !MonitorService.RUNNING) {
            handler.postDelayed(new Runnable() {
                @Override public void run() {
                    prefs.edit().putBoolean("monitor", true).apply();
                    Intent intent = new Intent(SettingsActivity.this, MonitorService.class);
                    try {
                        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent);
                        else startService(intent);
                    } catch (Throwable ignored) {
                        // 起不来就等主界面再试。
                    }
                }
            }, 400);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        bind();
        handler.postDelayed(new Runnable() {
            @Override public void run() { bind(); }
        }, 300);
    }

    private int dp(int value) {
        return Theme.dp(this, value);
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(theme.bg);
        scroll.setFillViewport(true);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(22), dp(20), dp(36));
        scroll.addView(content);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView back = text(14, theme.text);
        back.setText("‹ 返回");
        back.setPadding(dp(12), dp(8), dp(12), dp(8));
        back.setBackground(theme.pressable(theme.chipBg, dp(16)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        header.addView(back);

        TextView title = text(20, theme.text);
        title.setText("设置");
        title.setTypeface(null, Typeface.BOLD);
        title.setPadding(dp(12), 0, 0, 0);
        header.addView(title);
        content.addView(header);

        // 提醒间隔
        LinearLayout intervalCard = card();
        TextView label = text(13, theme.sub);
        label.setText("提醒间隔");
        intervalCard.addView(label);

        intervalValue = text(30, theme.text);
        intervalValue.setTypeface(null, Typeface.BOLD);
        intervalValue.setPadding(0, dp(4), 0, dp(2));
        intervalCard.addView(intervalValue);

        TextView hint = text(12, theme.sub);
        hint.setText("每到这个分钟数的整数倍，提醒一次该应用的今日用量");
        intervalCard.addView(hint);

        LinearLayout presets = new LinearLayout(this);
        presets.setOrientation(LinearLayout.HORIZONTAL);
        presets.setPadding(0, dp(12), 0, 0);
        for (int choice : UsageData.INTERVAL_CHOICES) {
            TextView chip = text(13, theme.text);
            chip.setText(String.valueOf(choice));
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(0, dp(7), 0, dp(7));
            chip.setBackground(theme.pressable(theme.chipBg, dp(12)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = dp(6);
            chip.setLayoutParams(lp);
            final int minutes = choice;
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    UsageData.setIntervalMinutes(SettingsActivity.this, minutes);
                    bind();
                }
            });
            presets.addView(chip);
        }
        intervalCard.addView(presets);

        TextView custom = text(13, theme.accent);
        custom.setText("自定义分钟数…");
        custom.setPadding(0, dp(14), 0, 0);
        custom.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askInterval(); }
        });
        intervalCard.addView(custom);
        content.addView(intervalCard);

        // 悬浮岛显示时长
        LinearLayout islandCard = card();
        TextView islandLabel = text(13, theme.sub);
        islandLabel.setText("悬浮岛显示时长");
        islandCard.addView(islandLabel);

        islandValue = text(30, theme.text);
        islandValue.setTypeface(null, Typeface.BOLD);
        islandValue.setPadding(0, dp(4), 0, dp(2));
        islandCard.addView(islandValue);

        TextView islandHint = text(12, theme.sub);
        islandHint.setText("提醒弹出后停留多久自动收起");
        islandCard.addView(islandHint);

        LinearLayout islandPresets = new LinearLayout(this);
        islandPresets.setOrientation(LinearLayout.HORIZONTAL);
        islandPresets.setPadding(0, dp(12), 0, 0);
        for (int choice : UsageData.ISLAND_CHOICES) {
            TextView chip = text(13, theme.text);
            chip.setText(choice + "s");
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(0, dp(7), 0, dp(7));
            chip.setBackground(theme.pressable(theme.chipBg, dp(12)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = dp(6);
            chip.setLayoutParams(lp);
            final int seconds = choice;
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    UsageData.setIslandSeconds(SettingsActivity.this, seconds);
                    bind();
                }
            });
            islandPresets.addView(chip);
        }
        islandCard.addView(islandPresets);

        TextView islandCustom = text(13, theme.accent);
        islandCustom.setText("自定义秒数…");
        islandCustom.setPadding(0, dp(14), 0, 0);
        islandCustom.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askIsland(); }
        });
        islandCard.addView(islandCustom);
        content.addView(islandCard);

        // 忽略名单
        LinearLayout ignoreCard = card();
        ignoreValue = addRow(ignoreCard, "忽略的应用", new View.OnClickListener() {
            @Override public void onClick(View v) { askIgnore(); }
        });
        content.addView(ignoreCard);

        // 权限
        LinearLayout permCard = card();
        accessValue = addRow(permCard, "使用情况访问", new View.OnClickListener() {
            @Override public void onClick(View v) { openUsageAccess(); }
        });
        overlayValue = addRow(permCard, "悬浮窗权限", new View.OnClickListener() {
            @Override public void onClick(View v) { openOverlay(); }
        });
        batteryValue = addRow(permCard, "电池优化白名单", new View.OnClickListener() {
            @Override public void onClick(View v) { openBattery(); }
        });
        content.addView(permCard);

        // 监控与测试
        LinearLayout actionCard = card();
        monitorValue = addRow(actionCard, "开始 / 停止监控", new View.OnClickListener() {
            @Override public void onClick(View v) {
                toggleMonitor();
                bind();
            }
        });
        addRow(actionCard, "试一下悬浮岛", new View.OnClickListener() {
            @Override public void onClick(View v) { tryIsland(); }
        });
        addRow(actionCard, "立即提醒一次", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent intent = new Intent(SettingsActivity.this, MonitorService.class);
                intent.setAction("remind");
                startService(intent);
            }
        });
        content.addView(actionCard);

        // 诊断
        LinearLayout debugCard = card();
        TextView debugTitle = text(13, theme.sub);
        debugTitle.setText("诊断");
        debugCard.addView(debugTitle);
        debugView = text(11, theme.sub);
        debugView.setPadding(0, dp(6), 0, 0);
        debugView.setLineSpacing(dp(3), 1f);
        debugCard.addView(debugView);
        content.addView(debugCard);

        setContentView(scroll);
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(16), dp(18), dp(16));
        box.setBackground(theme.card(dp(20)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        box.setLayoutParams(lp);
        return box;
    }

    private TextView addRow(LinearLayout card, String label, View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(14), dp(4), dp(14));
        row.setClickable(true);
        row.setBackground(theme.pressable(0x00000000, dp(10)));
        row.setOnClickListener(listener);

        TextView name = text(15, theme.text);
        name.setText(label);
        row.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView value = text(13, theme.sub);
        row.addView(value);

        TextView arrow = text(16, theme.sub);
        arrow.setText("›");
        arrow.setPadding(dp(8), 0, 0, 0);
        row.addView(arrow);

        card.addView(row);
        return value;
    }

    private TextView text(int sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private void bind() {
        theme = Theme.of(this);
        intervalValue.setText(UsageData.intervalMinutes(this) + " 分钟");
        islandValue.setText(UsageData.islandSeconds(this) + " 秒");
        ignoreValue.setText(UsageData.ignoredLabels(this).size() + " 个");
        accessValue.setText(UsageData.hasUsageAccess(this) ? "已开启" : "去开启");
        overlayValue.setText(Island.allowed(this) ? "已开启" : "去开启");
        boolean battery = false;
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            battery = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Throwable ignored) {
            // 部分机型查不了。
        }
        batteryValue.setText(battery ? "已开启" : "去开启");
        monitorValue.setText(MonitorService.RUNNING ? "运行中" : "已停止");
        debugView.setText(UsageData.DEBUG
                + "\n间隔 " + UsageData.intervalMinutes(this) + " 分钟 · 忽略 "
                + UsageData.ignoredLabels(this).size() + " 个 · 悬浮岛 " + UsageData.islandSeconds(this) + " 秒"
                + "\n监控 " + (MonitorService.RUNNING ? "运行中" : "已停止")
                + (MonitorService.LAST_TICK_AT > 0
                    ? " · 最近一次判定 " + new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.CHINA)
                        .format(new java.util.Date(MonitorService.LAST_TICK_AT)) + " " + MonitorService.LAST_TICK_INFO
                    : " · 还没有判定记录"));
    }

    private void askInterval() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(UsageData.intervalMinutes(this)));
        input.setSelection(input.getText().length());
        int pad = dp(20);
        input.setPadding(pad, dp(6), pad, dp(6));

        new AlertDialog.Builder(this)
                .setTitle("提醒间隔（分钟）")
                .setMessage("可以填 1–240 之间的任意整数")
                .setView(input)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        int minutes;
                        try {
                            minutes = Integer.parseInt(input.getText().toString().trim());
                        } catch (NumberFormatException e) {
                            Toast.makeText(SettingsActivity.this, "要填数字", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (!UsageData.setIntervalMinutes(SettingsActivity.this, minutes)) {
                            Toast.makeText(SettingsActivity.this, "范围是 1–240 分钟", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        bind();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void askIsland() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(UsageData.islandSeconds(this)));
        input.setSelection(input.getText().length());
        int pad = dp(20);
        input.setPadding(pad, dp(6), pad, dp(6));

        new AlertDialog.Builder(this)
                .setTitle("悬浮岛显示时长（秒）")
                .setMessage("可以填 1–60 之间的任意整数")
                .setView(input)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        int seconds;
                        try {
                            seconds = Integer.parseInt(input.getText().toString().trim());
                        } catch (NumberFormatException e) {
                            Toast.makeText(SettingsActivity.this, "要填数字", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (!UsageData.setIslandSeconds(SettingsActivity.this, seconds)) {
                            Toast.makeText(SettingsActivity.this, "范围是 1–60 秒", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        bind();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void askIgnore() {
        final List<UsageData.AppUsage> list = UsageData.today(this);
        if (list.isEmpty()) {
            Toast.makeText(this, "今天还没有应用记录", Toast.LENGTH_SHORT).show();
            return;
        }
        final String[] labels = new String[list.size()];
        final boolean[] checked = new boolean[list.size()];
        Set<String> ignored = UsageData.ignoredLabels(this);
        for (int i = 0; i < list.size(); i++) {
            labels[i] = list.get(i).label;
            checked[i] = ignored.contains(labels[i]);
        }
        new AlertDialog.Builder(this)
                .setTitle("这些应用不提醒")
                .setMultiChoiceItems(labels, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                        checked[which] = isChecked;
                    }
                })
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        Set<String> next = new LinkedHashSet<>();
                        for (int i = 0; i < labels.length; i++) if (checked[i]) next.add(labels[i]);
                        UsageData.setIgnoredLabels(SettingsActivity.this, next);
                        bind();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void toggleMonitor() {
        if (MonitorService.RUNNING) {
            prefs.edit().putBoolean("monitor", false).apply();
            Intent intent = new Intent(this, MonitorService.class);
            intent.setAction("stop");
            try {
                startService(intent);
            } catch (Throwable ignored) {
                // 已经停了。
            }
        } else {
            prefs.edit().putBoolean("monitor", true).apply();
            Intent intent = new Intent(this, MonitorService.class);
            try {
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent);
                else startService(intent);
            } catch (Throwable t) {
                Toast.makeText(this, "起不来：" + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    private void tryIsland() {
        if (!Island.allowed(this)) {
            Toast.makeText(this, "还没打开悬浮窗权限", Toast.LENGTH_LONG).show();
            openOverlay();
            return;
        }
        List<UsageData.AppUsage> list = UsageData.today(this);
        String top = list.isEmpty() ? "还没有数据" : list.get(0).label + " 今日 " + UsageData.fmt(list.get(0).millis);
        Island.show(this, top, "", UsageData.islandMillis(this), -1f);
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

    private void openBattery() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
                return;
            }
        } catch (Throwable ignored) {
            // 厂商拦了页面就退到列表。
        }
        try {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        } catch (Throwable ignored) {
            // 打不开就算了。
        }
    }
}
