package io.dsh.screentime;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 悬浮岛：屏幕顶部一块圆角小条，可点开 App，几秒后自动收起。 */
public final class Island {

    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static View current;

    private Island() {}

    public static boolean allowed(Context ctx) {
        return Settings.canDrawOverlays(ctx);
    }

    public static boolean show(Context ctx, String title, String detail) {
        return show(ctx, title, detail, 6500L, -1f);
    }

    public static boolean show(Context ctx, String title, String detail, long durationMs) {
        return show(ctx, title, detail, durationMs, -1f);
    }

    /** 窗口占满屏宽、内容居中，避免任何横向裁切；底部不再画进度条。 */
    public static boolean show(final Context ctx, String title, String detail, long durationMs, float progress) {
        if (!allowed(ctx)) return false;
        final WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
        if (wm == null) return false;
        hide(ctx);

        Theme theme = Theme.of(ctx);

        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dpH(ctx, 22), dpH(ctx, 12), dpH(ctx, 22), dpH(ctx, 13));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(theme.dark ? 0xF21A1D23 : 0xF21F2126);
        bg.setCornerRadius(dpH(ctx, 28));
        bg.setStroke(dpH(ctx, 1), 0x33FFFFFF);
        box.setBackground(bg);
        box.setElevation(dpH(ctx, 12));

        int screenWidth = screenWidth(ctx);
        int maxText = Math.max(dpH(ctx, 180), screenWidth - dpH(ctx, 96));

        TextView line = new TextView(ctx);
        line.setText(title);
        line.setTextColor(Color.WHITE);
        line.setTextSize(15);
        line.setGravity(Gravity.CENTER);
        line.setMaxLines(2);
        line.setEllipsize(TextUtils.TruncateAt.END);
        line.setMaxWidth(maxText);
        box.addView(line);

        if (detail != null && detail.length() > 0) {
            TextView sub = new TextView(ctx);
            sub.setText(detail);
            sub.setTextColor(0xB3FFFFFF);
            sub.setTextSize(12);
            sub.setGravity(Gravity.CENTER);
            sub.setMaxLines(1);
            sub.setMaxWidth(maxText);
            box.addView(sub);
        }

        LinearLayout outer = new LinearLayout(ctx);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setGravity(Gravity.CENTER_HORIZONTAL);
        outer.addView(box, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP;
        lp.y = statusBarHeight(ctx) + dpH(ctx, 10);
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }

        outer.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hide(ctx);
                try {
                    Intent intent = new Intent(ctx, MainActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    ctx.startActivity(intent);
                } catch (Throwable ignored) {
                    // 后台拉起被系统拦了就算了。
                }
            }
        });

        try {
            wm.addView(outer, lp);
        } catch (Throwable ignored) {
            return false;
        }
        final View shown = outer;
        current = outer;
        HANDLER.postDelayed(new Runnable() {
            @Override public void run() {
                if (current == shown) hide(ctx);
            }
        }, durationMs);
        return true;
    }

    public static void hide(Context ctx) {
        if (current == null) return;
        WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
        try {
            if (wm != null) wm.removeViewImmediate(current);
        } catch (Throwable ignored) {
            // 已经被系统收走了。
        }
        current = null;
    }

    private static int screenWidth(Context ctx) {
        DisplayMetrics metrics = ctx.getResources().getDisplayMetrics();
        return metrics.widthPixels;
    }

    private static int statusBarHeight(Context ctx) {
        int id = ctx.getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (id > 0) {
            int height = ctx.getResources().getDimensionPixelSize(id);
            if (height > 0) return height;
        }
        return dpH(ctx, 28);
    }

    private static int dpH(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }
}
