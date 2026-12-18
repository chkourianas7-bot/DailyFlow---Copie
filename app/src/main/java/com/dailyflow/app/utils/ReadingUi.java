package com.dailyflow.app.utils;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.ReadingBookEntity;

import java.io.InputStream;
import java.util.Locale;

/** Shared formatting and cover rendering for the reading screens. */
public final class ReadingUi {

    private static final int[] COVER_COLORS = {
            R.color.df_primary_container,
            R.color.df_purple_container,
            R.color.df_blue_container,
            R.color.df_yellow_container,
            R.color.df_surface_alt
    };

    private ReadingUi() {
    }

    public static void bindCover(Context context, ImageView cover, TextView initial,
                                 ReadingBookEntity book) {
        String title = book == null || book.title == null || book.title.trim().isEmpty()
                ? context.getString(R.string.reading_untitled_book) : book.title;
        String letter = title.trim().isEmpty()
                ? "?" : title.trim().substring(0, 1).toUpperCase(Locale.getDefault());
        initial.setText(letter);

        int colorRes = COVER_COLORS[Math.abs(title.hashCode()) % COVER_COLORS.length];
        int background = ContextCompat.getColor(context, colorRes);
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.RECTANGLE);
        shape.setCornerRadius(12 * context.getResources().getDisplayMetrics().density);
        shape.setColor(background);
        initial.setBackground(shape);
        initial.setVisibility(View.VISIBLE);

        String description = context.getString(R.string.reading_book_cover_cd, title);
        initial.setContentDescription(description);
        if (cover != null) {
            cover.setContentDescription(description);
            cover.setVisibility(View.GONE);
            cover.setImageDrawable(null);
        }

        String uri = book == null ? null : book.coverUri;
        if (cover == null || uri == null || uri.trim().isEmpty()) {
            return;
        }
        Bitmap bitmap = decode(context, uri);
        if (bitmap != null) {
            cover.setImageBitmap(bitmap);
            cover.setVisibility(View.VISIBLE);
            initial.setVisibility(View.INVISIBLE);
        }
    }

    private static Bitmap decode(Context context, String uri) {
        try {
            Uri parsed = Uri.parse(uri);
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream input = context.getContentResolver().openInputStream(parsed)) {
                BitmapFactory.decodeStream(input, null, bounds);
            }
            int sample = 1;
            int largest = Math.max(bounds.outWidth, bounds.outHeight);
            while (largest / sample > 640) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            try (InputStream input = context.getContentResolver().openInputStream(parsed)) {
                return BitmapFactory.decodeStream(input, null, options);
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    public static String statusLabel(Context context, String status) {
        if (ReadingBookEntity.STATUS_READING.equals(status)) {
            return context.getString(R.string.reading_status_reading);
        }
        if (ReadingBookEntity.STATUS_COMPLETED.equals(status)) {
            return context.getString(R.string.reading_status_completed);
        }
        if (ReadingBookEntity.STATUS_PAUSED.equals(status)) {
            return context.getString(R.string.reading_status_paused);
        }
        return context.getString(R.string.reading_status_planned);
    }

    public static void styleStatus(Context context, TextView view, String status) {
        int textColor;
        int background;
        if (ReadingBookEntity.STATUS_COMPLETED.equals(status)) {
            textColor = R.color.df_primary_dark;
            background = R.color.df_primary_container;
        } else if (ReadingBookEntity.STATUS_READING.equals(status)) {
            textColor = R.color.df_on_primary_container;
            background = R.color.df_green_soft;
        } else if (ReadingBookEntity.STATUS_PAUSED.equals(status)) {
            textColor = R.color.df_text_secondary;
            background = R.color.df_surface_alt;
        } else {
            textColor = R.color.df_on_primary_container;
            background = R.color.df_blue_container;
        }
        view.setText(statusLabel(context, status));
        view.setTextColor(ContextCompat.getColor(context, textColor));
        GradientDrawable pill = new GradientDrawable();
        pill.setShape(GradientDrawable.RECTANGLE);
        pill.setCornerRadius(20 * context.getResources().getDisplayMetrics().density);
        pill.setColor(ContextCompat.getColor(context, background));
        view.setBackground(pill);
        view.setPadding(UiUtils.dp(context, 10), UiUtils.dp(context, 4),
                UiUtils.dp(context, 10), UiUtils.dp(context, 4));
    }

    public static String duration(Context context, int minutes) {
        if (minutes < 60) {
            return context.getString(R.string.reading_minutes_format, minutes);
        }
        return context.getString(R.string.reading_hours_minutes, minutes / 60, minutes % 60);
    }

    public static String pagesLabel(Context context, int currentPage, int totalPages,
                                    int pagesRead) {
        if (totalPages > 0) {
            return context.getString(R.string.reading_pages_progress, currentPage, totalPages);
        }
        return context.getString(R.string.reading_pages_progress_unknown, pagesRead);
    }

    public static ColorStateList tint(Context context, int colorRes) {
        return ColorStateList.valueOf(ContextCompat.getColor(context, colorRes));
    }
}
