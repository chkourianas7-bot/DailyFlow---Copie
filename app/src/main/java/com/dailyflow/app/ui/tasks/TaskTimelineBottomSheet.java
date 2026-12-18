package com.dailyflow.app.ui.tasks;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.TaskActivityEventEntity;
import com.dailyflow.app.data.repository.TaskLifecycleRepository;
import com.dailyflow.app.utils.DateUtils;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Full append-only activity timeline. Events are shown newest first and grouped by the
 * local date on which they happened.
 */
public class TaskTimelineBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_TASK_ID = "arg_task_id";
    private static final DateTimeFormatter EVENT_TIME =
            DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault());
    private static final DateTimeFormatter STORED_DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss", Locale.US);

    private LinearLayout timelineContainer;
    private TextView emptyView;

    public static TaskTimelineBottomSheet newInstance(long taskId) {
        TaskTimelineBottomSheet sheet = new TaskTimelineBottomSheet();
        Bundle arguments = new Bundle();
        arguments.putLong(ARG_TASK_ID, taskId);
        sheet.setArguments(arguments);
        return sheet;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_task_timeline, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        timelineContainer = view.findViewById(R.id.timeline_container);
        emptyView = view.findViewById(R.id.timeline_empty);
        long taskId = getArguments() == null ? 0L : getArguments().getLong(ARG_TASK_ID, 0L);
        TaskLifecycleRepository.getInstance(requireContext())
                .observeEvents(taskId)
                .observe(getViewLifecycleOwner(), this::bindEvents);
    }

    private void bindEvents(List<TaskActivityEventEntity> events) {
        timelineContainer.removeAllViews();
        boolean empty = events == null || events.isEmpty();
        emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) {
            return;
        }
        String currentDate = "";
        for (TaskActivityEventEntity event : events) {
            LocalDateTime createdAt = parseCreatedAt(event.createdAt);
            String dateKey = createdAt == null ? "" : createdAt.toLocalDate().toString();
            if (!dateKey.equals(currentDate)) {
                currentDate = dateKey;
                timelineContainer.addView(dateHeader(createdAt));
            }
            timelineContainer.addView(eventRow(event, createdAt));
        }
    }

    private View dateHeader(LocalDateTime createdAt) {
        TextView header = new TextView(requireContext());
        header.setText(createdAt == null
                ? "" : DateUtils.formatFullDate(createdAt.toLocalDate()));
        header.setTextAppearance(R.style.TextAppearance_DailyFlow_Label);
        header.setTextColor(requireContext().getColor(R.color.df_text_secondary));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(16);
        params.bottomMargin = dp(4);
        header.setLayoutParams(params);
        return header;
    }

    private View eventRow(TaskActivityEventEntity event, LocalDateTime createdAt) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(4);
        params.bottomMargin = dp(4);
        row.setLayoutParams(params);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setBackgroundResource(R.drawable.bg_pill);

        TextView title = new TextView(requireContext());
        title.setTextAppearance(R.style.TextAppearance_DailyFlow_Body);
        String time = createdAt == null ? "" : createdAt.format(EVENT_TIME);
        title.setText(time.isEmpty()
                ? eventLabel(requireContext(), event.type)
                : getString(R.string.timeline_event_with_time,
                eventLabel(requireContext(), event.type), time));
        row.addView(title);

        String detail = eventDetail(event);
        if (!detail.isEmpty()) {
            TextView note = new TextView(requireContext());
            note.setTextAppearance(R.style.TextAppearance_DailyFlow_Caption);
            note.setTextColor(requireContext().getColor(R.color.df_text_secondary));
            note.setText(detail);
            note.setMaxLines(4);
            note.setPadding(0, dp(2), 0, 0);
            row.addView(note);
        }
        return row;
    }

    /** Human-readable label for an activity event type. Shared with the editor preview. */
    public static String eventLabel(Context context, String type) {
        if (TaskActivityEventEntity.TYPE_CREATED.equals(type)) {
            return context.getString(R.string.timeline_event_created);
        }
        if (TaskActivityEventEntity.TYPE_STARTED.equals(type)) {
            return context.getString(R.string.timeline_event_started);
        }
        if (TaskActivityEventEntity.TYPE_PAUSED.equals(type)) {
            return context.getString(R.string.timeline_event_paused);
        }
        if (TaskActivityEventEntity.TYPE_RESUMED.equals(type)) {
            return context.getString(R.string.timeline_event_resumed);
        }
        if (TaskActivityEventEntity.TYPE_COMPLETED.equals(type)) {
            return context.getString(R.string.timeline_event_completed);
        }
        if (TaskActivityEventEntity.TYPE_CANCELLED.equals(type)) {
            return context.getString(R.string.timeline_event_cancelled);
        }
        if (TaskActivityEventEntity.TYPE_REOPENED.equals(type)) {
            return context.getString(R.string.timeline_event_reopened);
        }
        if (TaskActivityEventEntity.TYPE_SKIPPED.equals(type)) {
            return context.getString(R.string.timeline_event_skipped);
        }
        if (TaskActivityEventEntity.TYPE_POSTPONED.equals(type)) {
            return context.getString(R.string.timeline_event_postponed);
        }
        if (TaskActivityEventEntity.TYPE_DEADLINE_CHANGED.equals(type)) {
            return context.getString(R.string.timeline_event_deadline_changed);
        }
        if (TaskActivityEventEntity.TYPE_NOTE_ADDED.equals(type)) {
            return context.getString(R.string.timeline_event_note_added);
        }
        if (TaskActivityEventEntity.TYPE_SESSION_CORRECTED.equals(type)) {
            return context.getString(R.string.timeline_event_session_corrected);
        }
        if (TaskActivityEventEntity.TYPE_OVERDUE_REVIEWED.equals(type)) {
            return context.getString(R.string.timeline_event_overdue_reviewed);
        }
        if (TaskActivityEventEntity.TYPE_REMINDER_DISMISSED.equals(type)) {
            return context.getString(R.string.timeline_event_reminder_dismissed);
        }
        return context.getString(R.string.timeline_event_unknown);
    }

    /** The reason text or code attached to an event, or an empty string. */
    public static String eventDetail(TaskActivityEventEntity event) {
        if (event == null) {
            return "";
        }
        String text = event.reasonText == null ? "" : event.reasonText.trim();
        if (!text.isEmpty()) {
            return text;
        }
        return event.reasonCode == null ? "" : event.reasonCode.trim();
    }

    static LocalDateTime parseCreatedAt(String iso) {
        if (iso == null || iso.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDateTime.parse(iso.trim(), STORED_DATE_TIME);
        } catch (Exception ignored) {
            return null;
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
