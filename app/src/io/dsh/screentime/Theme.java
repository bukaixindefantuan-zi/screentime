package io.dsh.screentime;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;

/** 浅色 / 深色两套色值和常用尺寸，界面上不再出现魔法色值。 */
public final class Theme {

    public final boolean dark;
    public final int bg;
    public final int card;
    public final int text;
    public final int sub;
    public final int accent;
    public final int accentSoft;
    public final int divider;
    public final int chipBg;
    public final int warn;

    private Theme(boolean dark) {
        this.dark = dark;
        this.bg = Color.parseColor(dark ? "#0F1115" : "#F5F6F8");
        this.card = Color.parseColor(dark ? "#1A1D23" : "#FFFFFF");
        this.text = Color.parseColor(dark ? "#F2F4F8" : "#15181D");
        this.sub = Color.parseColor(dark ? "#9AA3AF" : "#6B7280");
        this.accent = Color.parseColor(dark ? "#6EA8FF" : "#2F6BFF");
        this.accentSoft = Color.parseColor(dark ? "#33537F" : "#E4ECFF");
        this.divider = Color.parseColor(dark ? "#262B33" : "#EEF0F3");
        this.chipBg = Color.parseColor(dark ? "#232830" : "#F0F2F6");
        this.warn = Color.parseColor(dark ? "#F0B45A" : "#B45309");
    }

    public static Theme of(Context ctx) {
        Configuration config = ctx.getResources().getConfiguration();
        boolean dark = (config.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        return new Theme(dark);
    }

    public static int dp(Context ctx, float value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }

    public float sp(float value, Context ctx) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, ctx.getResources().getDisplayMetrics());
    }

    public GradientDrawable card(float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(card);
        d.setCornerRadius(radius);
        return d;
    }

    public GradientDrawable chip(float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(chipBg);
        d.setCornerRadius(radius);
        return d;
    }

    public GradientDrawable filled(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    /** 带按压态的圆角背景，替代纯 GradientDrawable，点按有反馈。 */
    public StateListDrawable pressable(int normal, float radius) {
        StateListDrawable s = new StateListDrawable();
        GradientDrawable pressed = new GradientDrawable();
        pressed.setColor(dark ? 0xFF2B3138 : 0xFFE9ECF1);
        pressed.setCornerRadius(radius);
        GradientDrawable rest = new GradientDrawable();
        rest.setColor(normal);
        rest.setCornerRadius(radius);
        s.addState(new int[] { android.R.attr.state_pressed }, pressed);
        s.addState(new int[0], rest);
        return s;
    }
}
