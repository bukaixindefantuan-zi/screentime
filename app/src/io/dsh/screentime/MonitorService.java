package io.dsh.screentime;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

/** 前台服务：盯着当前应用，它的「今日使用」每跨过一个提醒间隔就弹一次。 */
public class MonitorService extends Service {

    public static final String CHANNEL_ONGOING = "screen_time_ongoing";
    public static final String CHANNEL_REMIND = "screen_time_remind_v2";
    private static final long TICK = 15_000L;
    private static final int NOTIFY_ID = 41;

    public static volatile boolean RUNNING = false;
    public static volatile long LAST_AT = 0L;
    public static volatile String LAST_TEXT = "";
    public static volatile boolean LAST_ISLAND = false;
    public static volatile String LAST_TOP = "";
    public static volatile long LAST_TODAY = 0L;
    public static volatile long NEXT_AT = 0L;
    public static volatile long LAST_TICK_AT = 0L;
    public static volatile String LAST_TICK_INFO = "";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, Integer> buckets = new HashMap<>();
    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                lastCheck = System.currentTimeMillis();
            }
        }
    };
    private String currentPkg;
    private String lastNonSelf;
    private long lastCheck;
    private String day;
    private int lastInterval = -1;
    private String lastOngoing = "";
    private boolean running;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            try {
                tick();
            } catch (Throwable ignored) {
                // 读不到就下一轮再说。
            }
            if (running) handler.postDelayed(this, TICK);
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        createChannels();
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_ON);
        try {
            registerReceiver(screenReceiver, filter);
        } catch (Throwable ignored) {
            // 注册失败不影响主流程。
        }
        startForeground(NOTIFY_ID, ongoingNotification("正在统计今天的使用时间"));
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "remind".equals(intent.getAction())) {
            forceRemind();
            return START_STICKY;
        }
        if (intent != null && "stop".equals(intent.getAction())) {
            running = false;
            handler.removeCallbacks(ticker);
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!running) {
            running = true;
            RUNNING = true;
            lastCheck = System.currentTimeMillis();
            handler.post(ticker);
        }
        return START_STICKY;
    }

    @Override public void onDestroy() {
        try {
            unregisterReceiver(screenReceiver);
        } catch (Throwable ignored) {
            // 没注册成功就不用解。
        }
        running = false;
        RUNNING = false;
        handler.removeCallbacks(ticker);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private boolean screenUsable() {
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm == null || !pm.isInteractive()) return false;
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        return km == null || !km.isKeyguardLocked();
    }

    private void tick() {
        long now = System.currentTimeMillis();
        String today = todayKey(now);
        if (day == null) day = today;
        if (!day.equals(today)) {
            day = today;
            buckets.clear();
        }
        int minutes = UsageData.intervalMinutes(this);
        if (minutes != lastInterval) {
            lastInterval = minutes;
            buckets.clear();
        }
        if (now < UsageData.pausedUntil(this)) {
            currentPkg = null;
            LAST_TOP = "";
            LAST_TODAY = 0;
            NEXT_AT = 0;
            return;
        }
        if (!screenUsable()) {
            currentPkg = null;
            LAST_TOP = "";
            LAST_TODAY = 0;
            NEXT_AT = 0;
            lastCheck = now;
            return;
        }
        String top = UsageData.foregroundPackage(this, Math.max(lastCheck, now - 60_000L));
        lastCheck = now;
        if (top != null) {
            if (!skip(top)) lastNonSelf = top;
            if (!top.equals(currentPkg)) currentPkg = top;
        }
        if (currentPkg == null || skip(currentPkg)) return;

        String label = UsageData.labelOf(this, currentPkg);
        if (UsageData.ignored(this, label)) {
            LAST_TOP = "";
            LAST_TODAY = 0;
            NEXT_AT = 0;
            return;
        }
        long intervalMs = minutes * 60_000L;
        long todayMs = todayMillisFor(currentPkg);
        int bucket = (int) (todayMs / intervalMs);
        Integer known = buckets.get(label);
        if (known == null) {
            buckets.put(label, bucket);
        } else if (bucket > known) {
            buckets.put(label, bucket);
            remind(currentPkg, todayMs, intervalMs);
        }
        LAST_TOP = currentPkg;
        LAST_TODAY = todayMs;
        NEXT_AT = (bucket + 1) * intervalMs;
        LAST_TICK_AT = now;
        LAST_TICK_INFO = label + " 今日 " + UsageData.fmt(todayMs) + " · 档位 " + bucket + "/" + minutes + "分";
        refreshOngoing(label, todayMs);
    }

    private String todayKey(long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        return c.get(Calendar.YEAR) + "-" + (c.get(Calendar.MONTH) + 1) + "-" + c.get(Calendar.DAY_OF_MONTH);
    }

    private long todayMillisFor(String pkg) {
        String label = UsageData.labelOf(this, pkg);
        for (UsageData.AppUsage row : UsageData.today(this)) {
            if (row.label.equals(label)) return row.millis;
        }
        return 0;
    }

    private void forceRemind() {
        String top = lastNonSelf;
        if (top == null) top = UsageData.foregroundPackage(this, System.currentTimeMillis() - 120_000L);
        if (top == null || skip(top)) {
            Island.show(this, "屏幕时间", "现在没认出前台应用", 8000L);
            return;
        }
        remind(top, todayMillisFor(top), UsageData.intervalMillis(this));
    }

    private void remind(String pkg, long todayMs, long intervalMs) {
        String label = UsageData.labelOf(this, pkg);
        String head = label + " 今日 " + UsageData.fmt(todayMs);
        float progress = intervalMs <= 0 ? -1f : (todayMs % intervalMs) / (float) intervalMs;
        LAST_ISLAND = Island.show(this, head, "", UsageData.islandMillis(this), progress);
        LAST_TEXT = head;
        LAST_AT = System.currentTimeMillis();
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            Notification.Builder builder = new Notification.Builder(this, CHANNEL_REMIND)
                    .setSmallIcon(android.R.drawable.ic_menu_recent_history)
                    .setContentTitle(head)
                    .setContentText("点开看今天的全部用量")
                    .setAutoCancel(true)
                    .setContentIntent(mainIntent());
            nm.notify(100, builder.build());
        }
        startForeground(NOTIFY_ID, ongoingNotification(head));
    }

    private void refreshOngoing(String label, long todayMs) {
        String text = "今日 " + UsageData.fmt(todayMs) + " · 现在 " + label;
        if (text.equals(lastOngoing)) return;
        lastOngoing = text;
        startForeground(NOTIFY_ID, ongoingNotification(text));
    }

    private boolean skip(String pkg) {
        if (pkg == null) return true;
        if (pkg.equals(getPackageName())) return true;
        if (pkg.equals("android") || pkg.equals("com.android.systemui")) return true;
        return pkg.contains("launcher");
    }

    private Notification ongoingNotification(String text) {
        return new Notification.Builder(this, CHANNEL_ONGOING)
                .setSmallIcon(android.R.drawable.ic_menu_recent_history)
                .setContentTitle("屏幕时间")
                .setContentText(text)
                .setOngoing(true)
                .setContentIntent(mainIntent())
                .build();
    }

    private PendingIntent mainIntent() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(this, 0, intent, flags);
    }

    private void createChannels() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ongoing = new NotificationChannel(CHANNEL_ONGOING, "统计运行中", NotificationManager.IMPORTANCE_LOW);
        ongoing.setShowBadge(false);
        nm.createNotificationChannel(ongoing);
        NotificationChannel remind = new NotificationChannel(CHANNEL_REMIND, "使用提醒", NotificationManager.IMPORTANCE_DEFAULT);
        remind.setShowBadge(true);
        nm.createNotificationChannel(remind);
    }
}
