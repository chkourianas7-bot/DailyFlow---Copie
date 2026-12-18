package com.dailyflow.app.ui.home;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.reminders.SoundPreview;
import com.dailyflow.app.utils.DateUtils;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Quick capture sheet: title, category, optional time and priority. Keeps the
 * one-line quick add fast while still allowing the common extras.
 */
public class QuickAddBottomSheet extends BottomSheetDialogFragment {

    public interface Listener {
        void onQuickAdd(String title, long categoryId, String time, String priority);
    }

    private final List<CategoryEntity> categories = new ArrayList<>();
    private Listener listener;
    private TextInputEditText titleInput;
    private MaterialAutoCompleteTextView categoryInput;
    private MaterialButton timeButton;
    private MaterialButtonToggleGroup priorityGroup;
    private String reminderTime;

    public void setCategories(List<CategoryEntity> list) {
        categories.clear();
        if (list != null) {
            categories.addAll(list);
        }
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_quick_add, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        titleInput = view.findViewById(R.id.quick_title);
        categoryInput = view.findViewById(R.id.quick_category);
        timeButton = view.findViewById(R.id.quick_time);
        priorityGroup = view.findViewById(R.id.quick_priority);

        if (!categories.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (CategoryEntity category : categories) {
                names.add(category.name);
            }
            categoryInput.setAdapter(new ArrayAdapter<>(requireContext(),
                    android.R.layout.simple_list_item_1, names));
            categoryInput.setText(names.get(0), false);
            categoryInput.setOnClickListener(v -> categoryInput.showDropDown());
        }

        timeButton.setOnClickListener(v -> pickTime());
        view.findViewById(R.id.quick_add_confirm).setOnClickListener(v -> submit());
        titleInput.requestFocus();
    }

    private void pickTime() {
        LocalTime current = DateUtils.parseTime(reminderTime);
        if (current == null) {
            current = LocalTime.of(9, 0);
        }
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_12H)
                .setHour(current.getHour())
                .setMinute(current.getMinute())
                .setTitleText(R.string.reminder_time)
                .build();
        picker.addOnPositiveButtonClickListener(dialog -> {
            reminderTime = String.format(Locale.US, "%02d:%02d",
                    picker.getHour(), picker.getMinute());
            timeButton.setText(DateUtils.formatTime(reminderTime));
        });
        picker.addOnNegativeButtonClickListener(dialog -> {
            reminderTime = null;
            timeButton.setText(R.string.no_time);
        });
        picker.show(getParentFragmentManager(), "quick_add_time");
    }

    private void submit() {
        String title = titleInput.getText() == null ? "" : titleInput.getText().toString().trim();
        if (title.isEmpty()) {
            titleInput.setError(getString(R.string.title_required));
            return;
        }
        long categoryId = 0;
        String selectedName = categoryInput.getText() == null
                ? "" : categoryInput.getText().toString();
        for (CategoryEntity category : categories) {
            if (category.name.contentEquals(selectedName)) {
                categoryId = category.id;
                break;
            }
        }
        if (categoryId <= 0 && !categories.isEmpty()) {
            categoryId = categories.get(0).id;
        }
        if (categoryId <= 0) {
            return;
        }
        String priority = TaskEntity.PRIORITY_NORMAL;
        int checked = priorityGroup.getCheckedButtonId();
        if (checked == R.id.quick_priority_high) {
            priority = TaskEntity.PRIORITY_HIGH;
        } else if (checked == R.id.quick_priority_low) {
            priority = TaskEntity.PRIORITY_LOW;
        }
        if (listener != null) {
            listener.onQuickAdd(title, categoryId, reminderTime, priority);
        }
        dismiss();
    }

    @Override
    public void onDestroyView() {
        SoundPreview.stop();
        super.onDestroyView();
    }
}
