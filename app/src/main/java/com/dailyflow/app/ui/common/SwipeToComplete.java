package com.dailyflow.app.ui.common;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.model.TaskWithCategory;

/**
 * Swipe right to mark a task done, swipe left to move it to tomorrow. Works with
 * both flat and sectioned adapters by asking them which task occupies a row;
 * header rows return null and never move.
 */
public class SwipeToComplete extends ItemTouchHelper.SimpleCallback {

    public interface Provider {
        TaskWithCategory taskAt(int position);
    }

    public interface Listener {
        void onComplete(TaskWithCategory item);
    }

    public interface MoveListener {
        void onMoveToTomorrow(TaskWithCategory item);
    }

    private final Provider provider;
    private final Listener listener;
    private final MoveListener moveListener;
    private final Paint completeBackground = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint moveBackground = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable completeIcon;
    private final Drawable moveIcon;
    private final int iconMargin;
    private final int iconSize;

    public SwipeToComplete(Context context, Provider provider, Listener listener) {
        this(context, provider, listener, null);
    }

    public SwipeToComplete(Context context, Provider provider, Listener listener,
                           MoveListener moveListener) {
        super(0, moveListener == null
                ? ItemTouchHelper.RIGHT
                : ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT);
        this.provider = provider;
        this.listener = listener;
        this.moveListener = moveListener;
        completeBackground.setColor(ContextCompat.getColor(context, R.color.df_status_done));
        moveBackground.setColor(ContextCompat.getColor(context, R.color.df_blue));
        completeIcon = ContextCompat.getDrawable(context, R.drawable.ic_check);
        moveIcon = ContextCompat.getDrawable(context, R.drawable.ic_chevron_right);
        float density = context.getResources().getDisplayMetrics().density;
        iconMargin = (int) (24 * density);
        iconSize = (int) (24 * density);
    }

    @Override
    public boolean onMove(@NonNull RecyclerView recyclerView,
                          @NonNull RecyclerView.ViewHolder viewHolder,
                          @NonNull RecyclerView.ViewHolder target) {
        return false;
    }

    @Override
    public int getSwipeDirs(@NonNull RecyclerView recyclerView,
                            @NonNull RecyclerView.ViewHolder viewHolder) {
        TaskWithCategory item = provider.taskAt(viewHolder.getAdapterPosition());
        return item == null ? 0 : super.getSwipeDirs(recyclerView, viewHolder);
    }

    @Override
    public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
        TaskWithCategory item = provider.taskAt(viewHolder.getAdapterPosition());
        if (item == null) {
            return;
        }
        if (direction == ItemTouchHelper.LEFT && moveListener != null) {
            moveListener.onMoveToTomorrow(item);
        } else {
            listener.onComplete(item);
        }
    }

    @Override
    public void onChildDraw(@NonNull Canvas canvas, @NonNull RecyclerView recyclerView,
                            @NonNull RecyclerView.ViewHolder viewHolder, float dX, float dY,
                            int actionState, boolean isCurrentlyActive) {
        View itemView = viewHolder.itemView;
        if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE) {
            if (dX > 0) {
                canvas.drawRect(itemView.getLeft(), itemView.getTop(),
                        itemView.getLeft() + dX, itemView.getBottom(), completeBackground);
                drawIcon(canvas, completeIcon, itemView.getLeft() + iconMargin,
                        itemView, recyclerView);
            } else if (dX < 0 && moveListener != null) {
                canvas.drawRect(itemView.getRight() + dX, itemView.getTop(),
                        itemView.getRight(), itemView.getBottom(), moveBackground);
                drawIcon(canvas, moveIcon, itemView.getRight() - iconMargin - iconSize,
                        itemView, recyclerView);
            }
        }
        super.onChildDraw(canvas, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive);
    }

    private void drawIcon(Canvas canvas, Drawable icon, int left, View itemView,
                          RecyclerView recyclerView) {
        if (icon == null) {
            return;
        }
        int top = itemView.getTop() + (itemView.getHeight() - iconSize) / 2;
        Rect bounds = new Rect(left, top, left + iconSize, top + iconSize);
        icon.setBounds(bounds);
        icon.setTint(ContextCompat.getColor(recyclerView.getContext(), R.color.df_white));
        icon.draw(canvas);
    }
}
