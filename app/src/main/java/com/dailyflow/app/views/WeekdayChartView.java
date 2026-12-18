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

/**
 * Seven rounded bars, one per weekday, with the completion percentage for that
 * weekday. Drawn in code so it stays lightweight and theme aware.
 */
public class WeekdayChartView extends View {

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private int[] values = new int[7];
    private String[] labels = {"M", "T", "W", "T", "F", "S", "S"};
    private float density;

    public WeekdayChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        barPaint.setColor(ContextCompat.getColor(context, R.color.df_status_done));
        trackPaint.setColor(ContextCompat.getColor(context, R.color.df_surface_alt));
        labelPaint.setColor(ContextCompat.getColor(context, R.color.df_text_secondary));
        labelPaint.setTextSize(11 * getResources().getDisplayMetrics().scaledDensity);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        valuePaint.setColor(ContextCompat.getColor(context, R.color.df_text_primary));
        valuePaint.setTextSize(10 * getResources().getDisplayMetrics().scaledDensity);
        valuePaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(int[] percents, String[] weekdayLabels) {
        if (percents != null) {
            values = percents;
        }
        if (weekdayLabels != null) {
            labels = weekdayLabels;
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int count = 7;
        float slot = getWidth() / (float) count;
        float barWidth = Math.min(24 * density, slot * 0.5f);
        float labelHeight = 16 * density;
        float valueHeight = 14 * density;
        float top = valueHeight + 2 * density;
        float bottom = getHeight() - labelHeight;
        float radius = barWidth / 2f;

        for (int i = 0; i < count; i++) {
            float centerX = slot * i + slot / 2f;
            rect.set(centerX - barWidth / 2f, top, centerX + barWidth / 2f, bottom);
            canvas.drawRoundRect(rect, radius, radius, trackPaint);

            int value = Math.max(0, Math.min(100, values[i]));
            float height = (bottom - top) * value / 100f;
            float barTop = bottom - Math.max(height, 2 * density);
            rect.set(centerX - barWidth / 2f, barTop, centerX + barWidth / 2f, bottom);
            canvas.drawRoundRect(rect, radius, radius, barPaint);

            canvas.drawText(String.valueOf(value), centerX,
                    Math.max(valueHeight, barTop - 3 * density), valuePaint);
            canvas.drawText(i < labels.length ? labels[i] : "", centerX,
                    getHeight() - 4 * density, labelPaint);
        }
    }
}
