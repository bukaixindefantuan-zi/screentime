package io.dsh.screentime;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Process;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 用量数据：列表显示和提醒触发都用 today() 这一份，保证两个地方的数字永远一样。 */
public final class UsageData {

    public static final class AppUsage {
        public final String pkg;
        public final String label;
        public final long millis;

        AppUsage(String pkg, String label, long millis) {
            this.pkg = pkg;
            this.label = label;
            this.millis = millis;
        }
    }

    public static final int[] INTERVAL_CHOICES = {5, 10, 15, 20, 30, 60};
    public static final int INTERVAL_DEFAULT = 10;
    public static final int INTERVAL_MIN = 1;
    public static final int INTERVAL_MAX = 240;

    public static final int[] ISLAND_CHOICES = {3, 5, 8, 10, 15};
    public static final int ISLAND_DEFAULT = 6;
    public static final int ISLAND_MIN = 1;
    public static final int ISLAND_MAX = 60;

    public static volatile String DEBUG = "";
    private static List<AppUsage> cache;
    private static long cacheAt;

    private static final Set<String> NOT_APP = new HashSet<>(Arrays.asList(
            "限时使用", "显示类别", "每天", "近 7 天", "使用排行", "使用时长", "类别", "全部", "更多"));

    private UsageData() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("screen_time", Context.MODE_PRIVATE);
    }

    // ---- 设置项 ----

    /** 用户自己填的分钟数，合法范围 1–240；脏数据回落到默认 10。 */
    public static int intervalMinutes(Context ctx) {
        int value = prefs(ctx).getInt("interval_min", INTERVAL_DEFAULT);
        if (value < INTERVAL_MIN || value > INTERVAL_MAX) return INTERVAL_DEFAULT;
        return value;
    }

    public static long intervalMillis(Context ctx) {
        return intervalMinutes(ctx) * 60_000L;
    }

    public static boolean setIntervalMinutes(Context ctx, int minutes) {
        if (minutes < INTERVAL_MIN || minutes > INTERVAL_MAX) return false;
        prefs(ctx).edit().putInt("interval_min", minutes).apply();
        return true;
    }

    public static int islandSeconds(Context ctx) {
        int value = prefs(ctx).getInt("island_sec", ISLAND_DEFAULT);
        if (value < ISLAND_MIN || value > ISLAND_MAX) return ISLAND_DEFAULT;
        return value;
    }

    public static long islandMillis(Context ctx) {
        return islandSeconds(ctx) * 1000L;
    }

    public static boolean setIslandSeconds(Context ctx, int seconds) {
        if (seconds < ISLAND_MIN || seconds > ISLAND_MAX) return false;
        prefs(ctx).edit().putInt("island_sec", seconds).apply();
        return true;
    }

    public static Set<String> ignoredLabels(Context ctx) {
        Set<String> raw = prefs(ctx).getStringSet("ignore", new HashSet<String>());
        return raw == null ? new HashSet<String>() : new HashSet<>(raw);
    }

    public static void setIgnoredLabels(Context ctx, Set<String> labels) {
        prefs(ctx).edit().putStringSet("ignore", new HashSet<>(labels)).apply();
    }

    public static boolean ignored(Context ctx, String label) {
        return label != null && ignoredLabels(ctx).contains(label);
    }

    public static long pausedUntil(Context ctx) {
        return prefs(ctx).getLong("paused_until", 0L);
    }

    public static void setPausedUntil(Context ctx, long at) {
        prefs(ctx).edit().putLong("paused_until", at).apply();
    }

    // ---- 基础能力 ----

    public static boolean hasUsageAccess(Context ctx) {
        AppOpsManager ops = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
        if (ops == null) return false;
        int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    public static long startOfToday() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static UsageStatsManager manager(Context ctx) {
        return (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
    }

    public static List<AppUsage> today(Context ctx) {
        long now = System.currentTimeMillis();
        if (cache != null && now - cacheAt < 10_000L) return cache;
        List<AppUsage> rows = compute(ctx);
        cache = rows;
        cacheAt = now;
        return rows;
    }

    public static boolean synced(Context ctx) {
        return syncedAt(ctx) >= startOfToday();
    }

    private static List<AppUsage> compute(Context ctx) {
        long begin = startOfToday();
        Map<String, Long> events = spans(ctx, begin, 0);
        List<AppUsage> syncedRows = syncedToday(ctx);
        Map<String, Long> totals = new LinkedHashMap<>();
        Map<String, String> pkgs = new HashMap<>();
        long syncAt = syncedAt(ctx);
        boolean hasSync = !syncedRows.isEmpty();

        if (hasSync) {
            for (AppUsage row : syncedRows) totals.put(row.label, row.millis);
            Map<String, Long> extra = spans(ctx, Math.max(syncAt, begin), 0);
            for (Map.Entry<String, Long> e : extra.entrySet()) {
                String label = labelOf(ctx, e.getKey());
                Long base = totals.get(label);
                totals.put(label, (base == null ? 0 : base) + e.getValue());
                pkgs.put(label, e.getKey());
            }
            for (Map.Entry<String, Long> e : events.entrySet()) {
                String label = labelOf(ctx, e.getKey());
                if (!totals.containsKey(label)) {
                    totals.put(label, e.getValue());
                    pkgs.put(label, e.getKey());
                }
            }
        } else {
            for (Map.Entry<String, Long> e : events.entrySet()) {
                String label = labelOf(ctx, e.getKey());
                totals.put(label, e.getValue());
                pkgs.put(label, e.getKey());
            }
        }

        List<AppUsage> rows = new ArrayList<>();
        long total = 0;
        String self = labelOf(ctx, ctx.getPackageName());
        for (Map.Entry<String, Long> e : totals.entrySet()) {
            total += e.getValue();
            if (e.getValue() < 60_000L) continue;
            if (e.getKey().equals(self)) continue;
            rows.add(new AppUsage(pkgs.get(e.getKey()), e.getKey(), e.getValue()));
        }
        Collections.sort(rows, new Comparator<AppUsage>() {
            @Override public int compare(AppUsage a, AppUsage b) { return Long.compare(b.millis, a.millis); }
        });

        Map<String, Long> bucket = byBucket(ctx);
        long bucketSum = 0;
        for (long v : bucket.values()) bucketSum += v;
        long eventSum = 0;
        for (long v : events.values()) eventSum += v;
        StringBuilder dbg = new StringBuilder();
        dbg.append(hasSync ? "来源：健康使用设备 + 同步后的实时" : "来源：系统事件（可见时长）");
        dbg.append("\n合计 ").append(fmt(total)).append(" · 事件法 ").append(fmt(eventSum))
           .append(" · 标签法 ").append(fmt(bucketSum));
        if (hasSync) dbg.append(" · 同步于 ").append(clock(syncAt));
        dbg.append("\n提醒间隔 ").append(intervalMinutes(ctx)).append(" 分钟");
        DEBUG = dbg.toString();
        return rows;
    }

    /** 今天每小时的使用量，给分时柱状图用。 */
    private static long[] hourCache;
    private static long hourCacheAt;

    public static long[] hourly(Context ctx) {
        long now = System.currentTimeMillis();
        if (hourCache != null && now - hourCacheAt < 30_000L) return hourCache;
        long[] hours = computeHourly(ctx);
        hourCache = hours;
        hourCacheAt = now;
        return hours;
    }

    private static long[] computeHourly(Context ctx) {
        long[] hours = new long[24];
        long begin = startOfToday();
        long end = System.currentTimeMillis();
        UsageStatsManager usm = manager(ctx);
        if (usm == null) return hours;
        UsageEvents events = usm.queryEvents(Math.max(0, begin - 1_000L), end);
        if (events == null) return hours;
        UsageEvents.Event event = new UsageEvents.Event();
        ArrayList<String> stack = new ArrayList<>();
        String topKey = null;
        long since = begin;
        while (events.hasNextEvent()) {
            events.getNextEvent(event);
            long ts = event.getTimeStamp();
            if (ts >= end) break;
            int type = event.getEventType();
            String pkg = event.getPackageName();
            if (type == 16 || type == 17) {
                addHours(hours, since, ts, begin);
                topKey = null;
                stack.clear();
                since = ts;
                continue;
            }
            if (pkg == null) continue;
            String cls = event.getClassName() == null ? "" : event.getClassName().toString();
            String key = pkg + "|" + cls;
            if (type == UsageEvents.Event.ACTIVITY_RESUMED) {
                stack.remove(key);
                stack.add(key);
            } else if (type == UsageEvents.Event.ACTIVITY_PAUSED) {
                continue;
            } else if (type == UsageEvents.Event.ACTIVITY_STOPPED) {
                stack.remove(key);
            } else {
                continue;
            }
            String nextKey = stack.isEmpty() ? null : stack.get(stack.size() - 1);
            boolean changed = nextKey == null ? topKey != null : !nextKey.equals(topKey);
            if (changed) {
                addHours(hours, since, ts, begin);
                topKey = nextKey;
                since = ts;
            }
        }
        addHours(hours, since, end, begin);
        return hours;
    }

    private static void addHours(long[] hours, long from, long to, long begin) {
        long start = Math.max(from, begin);
        long span = to - start;
        if (span <= 0) return;
        long end = Math.min(to, begin + 24L * 3600_000L);
        long cursor = start;
        while (cursor < end) {
            int hour = (int) ((cursor - begin) / 3600_000L);
            long next = Math.min(end, begin + (hour + 1L) * 3600_000L);
            if (hour >= 0 && hour < 24) hours[hour] += next - cursor;
            cursor = next;
        }
    }

    private static Map<String, Long> byBucket(Context ctx) {
        long begin = startOfToday();
        Map<String, Long> map = new HashMap<>();
        UsageStatsManager usm = manager(ctx);
        if (usm == null) return map;
        List<UsageStats> stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, begin, System.currentTimeMillis());
        if (stats == null) return map;
        for (UsageStats s : stats) {
            if (s.getLastTimeUsed() < begin) continue;
            String pkg = s.getPackageName();
            long ms = s.getTotalTimeInForeground();
            if (ms <= 0) continue;
            Long old = map.get(pkg);
            map.put(pkg, old == null ? ms : Math.max(old, ms));
        }
        return map;
    }

    /** 事件法：按「包名+页面」的前台栈算每段时长（暂停不算离开，真正 stop / 熄屏才算）。 */
    private static Map<String, Long> spans(Context ctx, long from, int unused) {
        Map<String, Long> sums = new HashMap<>();
        long end = System.currentTimeMillis();
        UsageStatsManager usm = manager(ctx);
        if (usm == null) return sums;
        UsageEvents events = usm.queryEvents(Math.max(0, from - 1_000L), end);
        if (events == null) return sums;
        UsageEvents.Event event = new UsageEvents.Event();
        ArrayList<String> stack = new ArrayList<>();
        String topKey = null;
        String topPkg = null;
        long since = from;
        while (events.hasNextEvent()) {
            events.getNextEvent(event);
            long ts = event.getTimeStamp();
            if (ts >= end) break;
            int type = event.getEventType();
            String pkg = event.getPackageName();
            if (type == 16 || type == 17) {
                if (topPkg != null) addSpan(sums, topPkg, since, ts, from);
                topKey = null;
                topPkg = null;
                stack.clear();
                since = ts;
                continue;
            }
            if (pkg == null) continue;
            String cls = event.getClassName() == null ? "" : event.getClassName().toString();
            String key = pkg + "|" + cls;
            if (type == UsageEvents.Event.ACTIVITY_RESUMED) {
                stack.remove(key);
                stack.add(key);
            } else if (type == UsageEvents.Event.ACTIVITY_PAUSED) {
                continue;
            } else if (type == UsageEvents.Event.ACTIVITY_STOPPED) {
                stack.remove(key);
            } else {
                continue;
            }
            String nextKey = stack.isEmpty() ? null : stack.get(stack.size() - 1);
            String nextPkg = nextKey == null ? null : nextKey.substring(0, nextKey.indexOf('|'));
            boolean changed = nextKey == null ? topKey != null : !nextKey.equals(topKey);
            if (changed) {
                if (topPkg != null) addSpan(sums, topPkg, since, ts, from);
                topKey = nextKey;
                topPkg = nextPkg;
                since = ts;
            }
        }
        if (topPkg != null) addSpan(sums, topPkg, since, end, from);
        return sums;
    }

    private static void addSpan(Map<String, Long> sums, String pkg, long from, long to, long begin) {
        long start = Math.max(from, begin);
        long span = to - start;
        if (span <= 0) return;
        Long old = sums.get(pkg);
        sums.put(pkg, (old == null ? 0 : old) + span);
    }

    public static String foregroundPackage(Context ctx, long since) {
        UsageStatsManager usm = manager(ctx);
        if (usm == null) return null;
        UsageEvents events = usm.queryEvents(since, System.currentTimeMillis());
        if (events == null) return null;
        UsageEvents.Event event = new UsageEvents.Event();
        String top = null;
        while (events.hasNextEvent()) {
            events.getNextEvent(event);
            if (event.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) top = event.getPackageName();
        }
        return top;
    }

    public static String labelOf(Context ctx, String pkg) {
        if (pkg == null) return "";
        try {
            PackageManager pm = ctx.getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            CharSequence label = pm.getApplicationLabel(info);
            if (label != null && label.length() > 0) return label.toString();
        } catch (Throwable ignored) {
            // 卸载了或读不到名字，退回包名。
        }
        String[] parts = pkg.split("\\.");
        return parts.length > 0 ? parts[parts.length - 1] : pkg;
    }

    public static String fmt(long millis) {
        long minutes = Math.max(0, millis / 60_000L);
        if (minutes < 60) return minutes + " 分钟";
        long hours = minutes / 60;
        long rest = minutes % 60;
        return rest == 0 ? hours + " 小时" : hours + " 小时 " + rest + " 分";
    }

    private static String clock(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return String.format(Locale.CHINA, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    // ---- 从「健康使用设备」页面同步来的数据 ----

    public static void saveSynced(Context ctx, String dump) {
        String[] lines = dump.split("\n");
        LinkedHashMap<String, Long> map = new LinkedHashMap<>();
        ArrayList<String> recent = new ArrayList<>();
        for (String raw : lines) {
            String t = raw.trim();
            if (t.isEmpty()) continue;
            Long minutes = durationOf(t);
            if (minutes == null) {
                recent.add(t);
                if (recent.size() > 3) recent.remove(0);
                continue;
            }
            if (minutes <= 0) continue;
            String name = null;
            for (int i = recent.size() - 1; i >= 0; i--) {
                String candidate = recent.get(i);
                if (isAppName(candidate)) { name = candidate; break; }
            }
            recent.clear();
            if (name == null) continue;
            Long old = map.get(name);
            if (old == null || minutes > old) map.put(name, minutes);
        }
        if (map.size() < 2) return;
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Long> e : map.entrySet()) {
            sb.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        }
        prefs(ctx).edit().putString("synced_rows", sb.toString())
                .putLong("synced_at", System.currentTimeMillis()).apply();
        cacheAt = 0;
    }

    private static boolean isAppName(String value) {
        if (value == null) return false;
        String t = value.trim();
        if (t.length() == 0 || t.length() > 18) return false;
        if (NOT_APP.contains(t)) return false;
        if (durationOf(t) != null) return false;
        return !t.matches("^[0-9:：\\s\\-/.月日年]+$");
    }

    private static Long durationOf(String text) {
        String t = text.replace(" ", "");
        Matcher m = Pattern.compile("(\\d+)小时(?:(\\d+)分(?:钟)?)?").matcher(t);
        if (m.find()) {
            long h = Long.parseLong(m.group(1));
            long mm = m.group(2) == null ? 0 : Long.parseLong(m.group(2));
            return h * 60 + mm;
        }
        m = Pattern.compile("(\\d+)分(?:钟)?").matcher(t);
        if (m.find() && t.length() <= 8) return Long.parseLong(m.group(1));
        return null;
    }

    public static List<AppUsage> syncedToday(Context ctx) {
        List<AppUsage> rows = new ArrayList<>();
        SharedPreferences sp = prefs(ctx);
        long at = sp.getLong("synced_at", 0);
        if (at < startOfToday()) return rows;
        String raw = sp.getString("synced_rows", "");
        if (raw == null || raw.isEmpty()) return rows;
        for (String line : raw.split("\n")) {
            String[] parts = line.split("\t");
            if (parts.length != 2) continue;
            try {
                rows.add(new AppUsage(null, parts[0], Long.parseLong(parts[1]) * 60_000L));
            } catch (NumberFormatException ignored) {
                // 跳过坏行。
            }
        }
        Collections.sort(rows, new Comparator<AppUsage>() {
            @Override public int compare(AppUsage a, AppUsage b) { return Long.compare(b.millis, a.millis); }
        });
        return rows;
    }

    public static long syncedAt(Context ctx) {
        return prefs(ctx).getLong("synced_at", 0);
    }
}
