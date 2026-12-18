package com.dailyflow.app.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.dailyflow.app.R;
import com.dailyflow.app.data.model.ReadingDayStat;

import java.util.Collections;
import java.util.List;

/**
 * Simple pages-per-day bar chart. Uses the same Canvas approach as the existing
 * charts so no extra chart dependency is needed.
 */
public class ReadingBarChartView extends View {

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint emptyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint todayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private List<ReadingDayStat> days = Collections.emptyList();
    private float density;
    private int emptyColor;
    private int barColor;
    private int todayColor;

    public ReadingBarChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        emptyColor = ContextCompat.getColor(context, R.color.df_surface_alt);
        barColor = ContextCompat.getColor(context, R.color.df_primary);
        todayColor = ContextCompat.getColor(context, R.color.df_primary_dark);
    }

    public void setDays(List<ReadingDayStat> days) {
        this.days = days == null ? Collections.emptyList() : days;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int count = days.size();
        if (count == 0) {
            return;
        }
        int max = 1;
        for (ReadingDayStat day : days) {
            max = Math.max(max, day.pages);
        }
        float gap = Math.max(2 * density, (getWidth() * 0.018f));
        float barWidth = Math.max(3 * density,
                (getWidth() - gap * (count - 1)) / count);
        float baseline = getHeight() - 2 * density;
        float radius = Math.min(4 * density, barWidth / 2f);

        for (int i = 0; i < count; i++) {
            ReadingDayStat day = days.get(i);
            float left = i * (barWidth + gap);
            float available = baseline - 4 * density;
            float height = Math.max(3 * density, available * day.pages / max);
            rect.set(left, baseline - height, left + barWidth, baseline);
            Paint paint = day.pages == 0 ? emptyPaint : barPaint;
            if (day.pages == 0) {
                paint.setColor(emptyColor);
            } else if (i == count - 1) {
                paint = todayPaint;
                paint.setColor(todayColor);
            } else {
                paint.setColor(barColor);
            }
            canvas.drawRoundRect(rect, radius, radius, paint);
        }
    }
}
