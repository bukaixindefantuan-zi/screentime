package io.dsh.screentime;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.util.Calendar;

/** 今天 24 小时的用量柱状图。 */
public class HourChartView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Theme theme;
    private long[] hours = new long[24];

    public HourChartView(Context ctx, Theme theme) {
        super(ctx);
        this.theme = theme;
    }

    public void setHours(long[] data) {
        hours = data == null ? new long[24] : data;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        long max = 1;
        for (long v : hours) max = Math.max(max, v);
        int nowHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        float gap = Math.max(2f, w / 96f);
        float barW = (w - gap * 23) / 24f;
        for (int i = 0; i < 24; i++) {
            float left = i * (barW + gap);
            float ratio = (float) hours[i] / max;
            float barH = Math.max(hours[i] > 0 ? h * 0.03f : 0f, h * ratio);
            paint.setColor(i == nowHour ? theme.accent : theme.accentSoft);
            rect.set(left, h - barH, left + barW, h);
            canvas.drawRoundRect(rect, barW / 2f, barW / 2f, paint);
        }
    }
}
