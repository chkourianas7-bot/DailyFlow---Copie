package com.dailyflow.app.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.dailyflow.app.R;
import com.dailyflow.app.data.model.DayProgress;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lightweight completion-trend chart drawn with Canvas so the app stays dependency free.
 * Days without scheduled tasks are skipped so the line reflects real data only.
 */
public class TrendChartView extends View {

    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final List<DayProgress> points = new ArrayList<>();

    public TrendChartView(Context context) {
        this(context, null);
    }

    public TrendChartView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public TrendChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        int primary = ContextCompat.getColor(getContext(), R.color.df_primary);
        int grid = ContextCompat.getColor(getContext(), R.color.df_border);
        int label = ContextCompat.getColor(getContext(), R.color.df_text_secondary);

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(dp(2.5f));
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setColor(primary);

        fillPaint.setStyle(Paint.Style.FILL);

        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(primary);

        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(dp(1f));
        gridPaint.setColor(grid);

        labelPaint.setColor(label);
        labelPaint.setTextSize(dp(10f));
        labelPaint.setAntiAlias(true);
    }

    public void setData(List<DayProgress> days) {
        points.clear();
        if (days != null) {
            for (DayProgress day : days) {
                if (day.total > 0) {
                    points.add(day);
                }
            }
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float left = dp(8f);
        float right = getWidth() - dp(8f);
        float top = dp(10f);
        float bottom = getHeight() - dp(22f);
        if (right <= left || bottom <= top) {
            return;
        }

        for (int step = 0; step <= 4; step++) {
            float y = bottom - (bottom - top) * step / 4f;
            canvas.drawLine(left, y, right, y, gridPaint);
        }

        if (points.size() < 2) {
            labelPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(getContext().getString(R.string.no_data),
                    (left + right) / 2f, (top + bottom) / 2f, labelPaint);
            return;
        }

        float spacing = (right - left) / (points.size() - 1);
        Path line = new Path();
        Path fill = new Path();
        for (int i = 0; i < points.size(); i++) {
            float x = left + spacing * i;
            float y = bottom - (bottom - top) * (points.get(i).percent / 100f);
            if (i == 0) {
                line.moveTo(x, y);
                fill.moveTo(x, bottom);
                fill.lineTo(x, y);
            } else {
                line.lineTo(x, y);
                fill.lineTo(x, y);
            }
        }
        fill.lineTo(left + spacing * (points.size() - 1), bottom);
        fill.close();

        fillPaint.setShader(new LinearGradient(0, top, 0, bottom,
                withAlpha(ContextCompat.getColor(getContext(), R.color.df_primary), 0.28f),
                Color.TRANSPARENT, Shader.TileMode.CLAMP));
        canvas.drawPath(fill, fillPaint);
        canvas.drawPath(line, linePaint);

        int labelStep = Math.max(1, points.size() / 4);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < points.size(); i++) {
            float x = left + spacing * i;
            float y = bottom - (bottom - top) * (points.get(i).percent / 100f);
            canvas.drawCircle(x, y, dp(2.5f), dotPaint);
            if (i % labelStep == 0 || i == points.size() - 1) {
                String label = String.format(Locale.getDefault(), "%d",
                        points.get(i).date.getDayOfMonth());
                canvas.drawText(label, x, getHeight() - dp(6f), labelPaint);
            }
        }
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private static int withAlpha(int color, float alpha) {
        return Color.argb(Math.round(255 * alpha), Color.red(color),
                Color.green(color), Color.blue(color));
    }
}
