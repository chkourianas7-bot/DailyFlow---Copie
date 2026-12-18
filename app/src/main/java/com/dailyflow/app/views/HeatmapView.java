package com.dailyflow.app.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.dailyflow.app.R;

import java.time.LocalDate;

/**
 * Year completion heatmap. Each column is a week, each row a weekday, and the
 * last column is the current week. It is intentionally wider than the screen so
 * it can live inside a HorizontalScrollView, and a tap opens that day's tasks.
 */
public class HeatmapView extends View {

    private static final int FUTURE = -1;
    private static final int EMPTY = -2;

    public interface OnDayClickListener {
        void onDayClick(LocalDate date);
    }

    private final Paint emptyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private int[] values = new int[0];
    private LocalDate startDate;
    private OnDayClickListener listener;
    private int doneColor;
    private int containerColor;
    private int emptyColor;
    private float density;
    private float cell;
    private float gap;

    public HeatmapView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        doneColor = ContextCompat.getColor(context, R.color.df_status_done);
        containerColor = ContextCompat.getColor(context, R.color.df_primary_container);
        emptyColor = ContextCompat.getColor(context, R.color.df_surface_alt);
        gap = 3 * density;
        cell = 14 * density;
        setFocusable(true);
        setClickable(true);
    }

    public void setData(int[] percents, LocalDate startDate) {
        values = percents == null ? new int[0] : percents;
        this.startDate = startDate;
        requestLayout();
        invalidate();
    }

    public void setOnDayClickListener(OnDayClickListener listener) {
        this.listener = listener;
    }

    /** True when every cell is empty or in the future, so the UI can show a hint. */
    public boolean hasRecordedDays() {
        for (int value : values) {
            if (value >= 0) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int weeks = Math.max(1, values.length / 7);
        int width = (int) (weeks * (cell + gap) - gap);
        int height = (int) (7 * (cell + gap) - gap);
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int weeks = values.length / 7;
        if (weeks <= 0) {
            return;
        }
        float radius = Math.min(4 * density, cell / 3f);

        for (int week = 0; week < weeks; week++) {
            for (int day = 0; day < 7; day++) {
                int value = values[week * 7 + day];
                float left = week * (cell + gap);
                float top = day * (cell + gap);
                rect.set(left, top, left + cell, top + cell);

                if (value == FUTURE) {
                    paint.setColor(emptyColor);
                    paint.setAlpha(40);
                    canvas.drawRoundRect(rect, radius, radius, paint);
                } else if (value == EMPTY) {
                    emptyPaint.setColor(emptyColor);
                    emptyPaint.setAlpha(140);
                    canvas.drawRoundRect(rect, radius, radius, emptyPaint);
                } else {
                    paint.setColor(value >= 100 ? doneColor : containerColor);
                    if (value > 0 && value < 100) {
                        paint.setColor(blend(containerColor, doneColor, value / 100f));
                    }
                    canvas.drawRoundRect(rect, radius, radius, paint);
                }
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() != MotionEvent.ACTION_UP) {
            return super.onTouchEvent(event);
        }
        if (listener == null || startDate == null || values.length < 7) {
            return false;
        }
        int week = (int) (event.getX() / (cell + gap));
        int day = (int) (event.getY() / (cell + gap));
        if (week < 0 || week >= values.length / 7 || day < 0 || day > 6) {
            return false;
        }
        int index = week * 7 + day;
        if (values[index] == FUTURE) {
            return false;
        }
        performClick();
        listener.onDayClick(startDate.plusDays(index));
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private static int blend(int from, int to, float ratio) {
        float clamped = Math.max(0f, Math.min(1f, ratio));
        int red = (int) (android.graphics.Color.red(from)
                + (android.graphics.Color.red(to) - android.graphics.Color.red(from)) * clamped);
        int green = (int) (android.graphics.Color.green(from)
                + (android.graphics.Color.green(to) - android.graphics.Color.green(from)) * clamped);
        int blue = (int) (android.graphics.Color.blue(from)
                + (android.graphics.Color.blue(to) - android.graphics.Color.blue(from)) * clamped);
        return android.graphics.Color.rgb(red, green, blue);
    }
}
