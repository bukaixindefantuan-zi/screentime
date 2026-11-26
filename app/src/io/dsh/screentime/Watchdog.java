package io.dsh.screentime;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** 每 15 分钟检查一次前台服务还在不在，不在就拉起来；被系统杀掉后能自动恢复。 */
public class Watchdog extends BroadcastReceiver {

    public static final String ACTION = "io.dsh.screentime.WATCHDOG";
    private static final long EVERY = 15 * 60_000L;

    public static void schedule(Context ctx) {
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent intent = new Intent(ctx, Watchdog.class);
            intent.setAction(ACTION);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pending = PendingIntent.getBroadcast(ctx, 7, intent, flags);
            am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, EVERY, EVERY, pending);
        } catch (Throwable ignored) {
            // 部分 ROM 限制闹钟，失败就靠用户手动打开。
        }
    }

    @Override public void onReceive(Context context, Intent intent) {
        boolean wanted = context.getSharedPreferences("screen_time", Context.MODE_PRIVATE)
                .getBoolean("monitor", true);
        if (!wanted || MonitorService.RUNNING) return;
        try {
            Intent service = new Intent(context, MonitorService.class);
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(service);
            else context.startService(service);
        } catch (Throwable ignored) {
            // 后台启动被拦，等下次。
        }
    }
}
