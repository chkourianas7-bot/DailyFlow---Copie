package com.dailyflow.app.ui.categories;

import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.model.CategoryWithCount;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.ui.adapters.CategoryManageAdapter;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.IconUtils;
import com.dailyflow.app.utils.ThemeManager;
import com.dailyflow.app.viewmodel.CategoryViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class CategoriesActivity extends AppCompatActivity implements CategoryManageAdapter.Listener {

    private static final String[] COLORS = {
            "#9671C8", "#6499D4", "#258B55", "#E8BD57",
            "#E07A5F", "#3AA6A0", "#C77DA8", "#6B7C74"
    };
    private static final String[] ICONS = {
            "home", "work", "worship", "book", "health",
            "finance", "personal", "star", "calendar", "category"
    };

    private CategoryViewModel viewModel;
    private CategoryManageAdapter adapter;
    private View emptyState;
    private List<CategoryWithCount> items = Collections.emptyList();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_categories);
        ThemeManager.applySystemBars(this);
        viewModel = new ViewModelProvider(this).get(CategoryViewModel.class);

        MaterialToolbar toolbar = findViewById(R.id.categories_toolbar);
        toolbar.setNavigationOnClickListener(view -> finish());

        emptyState = findViewById(R.id.categories_empty);
        RecyclerView recycler = findViewById(R.id.categories_recycler);
        adapter = new CategoryManageAdapter(this);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        findViewById(R.id.fab_add_category).setOnClickListener(view ->
                showEditor(null));

        viewModel.getCategoriesWithCounts().observe(this, list -> {
            items = list == null ? Collections.emptyList() : list;
            adapter.submit(items);
            emptyState.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    private void showEditor(@Nullable CategoryWithCount existing) {
        View content = LayoutInflater.from(this).inflate(R.layout.dialog_category, null, false);
        TextInputLayout nameLayout = content.findViewById(R.id.category_name_layout);
        TextInputEditText nameInput = content.findViewById(R.id.category_name_input);
        LinearLayout colorContainer = content.findViewById(R.id.color_container);
        LinearLayout iconContainer = content.findViewById(R.id.icon_container);

        CategoryEntity category = existing == null
                ? new CategoryEntity() : existing.category;
        if (existing == null) {
            category.color = COLORS[2];
            category.icon = ICONS[0];
        }
        if (category.color == null || category.color.isEmpty()) {
            category.color = COLORS[2];
        }
        if (category.icon == null || category.icon.isEmpty()) {
            category.icon = ICONS[0];
        }
        nameInput.setText(category.name);
        if (category.name != null) {
            nameInput.setSelection(category.name.length());
        }

        final String[] selectedColor = {category.color};
        final String[] selectedIcon = {category.icon};
        renderColors(colorContainer, selectedColor[0], value -> {
            selectedColor[0] = value;
            renderColors(colorContainer, selectedColor[0], null);
            renderIcons(iconContainer, selectedIcon[0], selectedColor[0], icon -> {
                selectedIcon[0] = icon;
                renderIcons(iconContainer, selectedIcon[0], selectedColor[0], null);
            });
        });
        renderIcons(iconContainer, selectedIcon[0], selectedColor[0], value -> {
            selectedIcon[0] = value;
            renderIcons(iconContainer, selectedIcon[0], selectedColor[0], null);
        });

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(existing == null ? R.string.add_category : R.string.edit_category)
                .setView(content)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String name = nameInput.getText() == null
                            ? "" : nameInput.getText().toString().trim();
                    if (name.isEmpty()) {
                        nameLayout.setError(getString(R.string.category_name_required));
                        return;
                    }
                    nameLayout.setError(null);
                    category.name = name;
                    category.color = selectedColor[0];
                    category.icon = selectedIcon[0];
                    if (category.createdAt == null || category.createdAt.isEmpty()) {
                        category.createdAt = DateUtils.nowIsoDateTime();
                    }
                    viewModel.save(category, new Callback<CategoryEntity>() {
                        @Override
                        public void onSuccess(CategoryEntity result) {
                            Toast.makeText(CategoriesActivity.this,
                                    R.string.category_saved, Toast.LENGTH_SHORT).show();
                            dialog.dismiss();
                        }

                        @Override
                        public void onError(String message) {
                            nameLayout.setError(message);
                        }
                    });
                }));
        dialog.show();
    }

    private interface ValueCallback {
        void onSelected(String value);
    }

    private void renderColors(LinearLayout container, String selected,
                              @Nullable ValueCallback callback) {
        container.removeAllViews();
        for (String color : COLORS) {
            FrameLayout wrapper = new FrameLayout(this);
            LinearLayout.LayoutParams wrapperParams = new LinearLayout.LayoutParams(0,
                    dp(44), 1f);
            wrapper.setLayoutParams(wrapperParams);

            View swatch = new View(this);
            int size = dp(30);
            FrameLayout.LayoutParams swatchParams = new FrameLayout.LayoutParams(size, size);
            swatchParams.gravity = android.view.Gravity.CENTER;
            swatch.setLayoutParams(swatchParams);

            GradientDrawable background = new GradientDrawable();
            background.setShape(GradientDrawable.OVAL);
            background.setColor(IconUtils.parseColor(color, 0xFF258B55));
            if (color.equalsIgnoreCase(selected)) {
                background.setStroke(dp(3), ContextCompat.getColor(this,
                        R.color.df_text_primary));
            }
            swatch.setBackground(background);
            wrapper.addView(swatch);
            wrapper.setContentDescription(color);
            wrapper.setOnClickListener(view -> {
                if (callback != null) {
                    callback.onSelected(color);
                }
            });
            container.addView(wrapper);
        }
    }

    private void renderIcons(LinearLayout container, String selected, String color,
                             @Nullable ValueCallback callback) {
        container.removeAllViews();
        int tint = IconUtils.parseColor(color,
                ContextCompat.getColor(this, R.color.df_primary));
        for (String icon : ICONS) {
            FrameLayout wrapper = new FrameLayout(this);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(48), dp(48));
            params.setMarginEnd(dp(6));
            wrapper.setLayoutParams(params);

            GradientDrawable background = new GradientDrawable();
            background.setShape(GradientDrawable.OVAL);
            background.setColor(IconUtils.withAlpha(
                    ContextCompat.getColor(this, R.color.df_text_secondary), 0.08f));
            if (icon.equals(selected)) {
                background.setColor(IconUtils.withAlpha(tint, 0.18f));
                background.setStroke(dp(2), tint);
            }
            wrapper.setBackground(background);

            ImageView image = new ImageView(this);
            FrameLayout.LayoutParams imageParams = new FrameLayout.LayoutParams(dp(22), dp(22));
            imageParams.gravity = android.view.Gravity.CENTER;
            image.setLayoutParams(imageParams);
            image.setImageResource(IconUtils.iconRes(icon));
            ImageViewCompat.setImageTintList(image, ColorStateList.valueOf(
                    icon.equals(selected) ? tint
                            : ContextCompat.getColor(this, R.color.df_text_secondary)));
            wrapper.addView(image);
            wrapper.setContentDescription(icon);
            wrapper.setOnClickListener(view -> {
                if (callback != null) {
                    callback.onSelected(icon);
                }
            });
            container.addView(wrapper);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onEdit(CategoryWithCount item) {
        showEditor(item);
    }

    @Override
    public void onDelete(CategoryWithCount item) {
        if (item.taskCount == 0) {
            confirmDelete(item, false, 0L);
            return;
        }
        String[] options = {
                getString(R.string.move_tasks),
                getString(R.string.delete_tasks_too)
        };
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_category_title)
                .setMessage(getString(R.string.delete_category_message_tasks,
                        item.category.name, item.taskCount))
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        chooseTargetCategory(item);
                    } else {
                        confirmDelete(item, true, 0L);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void chooseTargetCategory(CategoryWithCount source) {
        List<CategoryWithCount> targets = new ArrayList<>();
        for (CategoryWithCount candidate : items) {
            if (candidate.category.id != source.category.id) {
                targets.add(candidate);
            }
        }
        if (targets.isEmpty()) {
            Toast.makeText(this, R.string.last_category_error, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[targets.size()];
        for (int i = 0; i < targets.size(); i++) {
            names[i] = targets.get(i).category.name;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.move_tasks_title)
                .setMessage(getString(R.string.move_tasks_message, source.category.name))
                .setItems(names, (dialog, which) ->
                        deleteCategory(source, false, targets.get(which).category.id))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void confirmDelete(CategoryWithCount item, boolean deleteTasks, long moveTo) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_category_title)
                .setMessage(deleteTasks
                        ? getString(R.string.delete_category_with_tasks_message,
                        item.category.name)
                        : getString(R.string.delete_category_message_no_tasks,
                        item.category.name))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) ->
                        deleteCategory(item, deleteTasks, moveTo))
                .show();
    }

    private void deleteCategory(CategoryWithCount item, boolean deleteTasks, long moveTo) {
        viewModel.delete(item.category.id, deleteTasks, moveTo, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                Toast.makeText(CategoriesActivity.this, R.string.category_deleted,
                        Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(CategoriesActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }
}
