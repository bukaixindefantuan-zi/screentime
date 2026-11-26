package io.dsh.screentime;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 一行排行：图标 + 名称 + 时长 + 占比条。 */
public class AppRowView extends LinearLayout {

    private final ImageView icon;
    private final TextView name;
    private final TextView time;
    private final View bar;
    private final Theme theme;

    public AppRowView(Context ctx, Theme theme) {
        super(ctx);
        this.theme = theme;
        setOrientation(VERTICAL);
        setPadding(0, Theme.dp(ctx, 8), 0, Theme.dp(ctx, 8));

        LinearLayout line = new LinearLayout(ctx);
        line.setOrientation(HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);

        icon = new ImageView(ctx);
        int size = Theme.dp(ctx, 28);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(size, size);
        ip.rightMargin = Theme.dp(ctx, 12);
        icon.setLayoutParams(ip);
        line.addView(icon);

        name = new TextView(ctx);
        name.setTextSize(15);
        name.setTextColor(theme.text);
        name.setSingleLine(true);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        name.setLayoutParams(np);
        line.addView(name);

        time = new TextView(ctx);
        time.setTextSize(14);
        time.setTextColor(theme.sub);
        line.addView(time);
        addView(line);

        bar = new View(ctx);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, Theme.dp(ctx, 3));
        bp.topMargin = Theme.dp(ctx, 6);
        bp.leftMargin = Theme.dp(ctx, 40);
        bar.setLayoutParams(bp);
        bar.setBackground(fill(theme.accent));
        addView(bar);
    }

    private GradientDrawable fill(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(Theme.dp(getContext(), 2));
        return d;
    }

    public void bind(UsageData.AppUsage row, long max, Drawable appIcon) {
        name.setText(row.label);
        time.setText(UsageData.fmt(row.millis));
        if (appIcon != null) {
            icon.setImageDrawable(appIcon);
        } else {
            icon.setImageDrawable(null);
            icon.setBackground(fill(theme.accentSoft));
        }
        float ratio = max <= 0 ? 0f : Math.max(0.04f, (float) row.millis / max);
        bar.post(new Runnable() {
            @Override public void run() {
                View parent = (View) bar.getParent();
                int full = parent.getWidth() - Theme.dp(getContext(), 40);
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) bar.getLayoutParams();
                lp.width = Math.max(Theme.dp(getContext(), 4), (int) (full * ratio));
                bar.setLayoutParams(lp);
            }
        });
    }
}
