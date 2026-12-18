package com.dailyflow.app.ui.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.ReadingSessionEntity;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.ReadingUi;

import java.util.ArrayList;
import java.util.List;

public class ReadingSessionAdapter
        extends RecyclerView.Adapter<ReadingSessionAdapter.SessionHolder> {

    public interface Listener {
        void onSessionClick(ReadingSessionEntity session);

        void onSessionDelete(ReadingSessionEntity session);
    }

    private final Listener listener;
    private final List<ReadingSessionEntity> items = new ArrayList<>();

    public ReadingSessionAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<ReadingSessionEntity> sessions) {
        items.clear();
        if (sessions != null) {
            items.addAll(sessions);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public SessionHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_reading_session, parent, false);
        return new SessionHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull SessionHolder holder, int position) {
        holder.bind(items.get(position), listener);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class SessionHolder extends RecyclerView.ViewHolder {

        private final TextView date;
        private final TextView pages;
        private final TextView range;
        private final TextView notes;
        private final ImageButton delete;

        SessionHolder(@NonNull View itemView) {
            super(itemView);
            date = itemView.findViewById(R.id.session_date);
            pages = itemView.findViewById(R.id.session_pages);
            range = itemView.findViewById(R.id.session_range);
            notes = itemView.findViewById(R.id.session_notes);
            delete = itemView.findViewById(R.id.session_delete);
        }

        void bind(ReadingSessionEntity session, Listener listener) {
            date.setText(DateUtils.formatMediumDate(DateUtils.parseDate(session.date)));
            pages.setText(itemView.getContext().getString(R.string.reading_log_format,
                    session.pagesRead, session.durationMinutes));
            String rangeText = session.startPage == session.endPage
                    ? itemView.getContext().getString(
                    R.string.reading_book_page, session.startPage)
                    : itemView.getContext().getString(R.string.reading_pages_progress,
                    session.startPage, session.endPage);
            range.setText(rangeText);
            if (session.notes == null || session.notes.trim().isEmpty()) {
                notes.setVisibility(View.GONE);
            } else {
                notes.setVisibility(View.VISIBLE);
                notes.setText(session.notes);
            }
            itemView.setOnClickListener(view -> {
                if (listener != null) {
                    listener.onSessionClick(session);
                }
            });
            delete.setOnClickListener(view -> {
                if (listener != null) {
                    listener.onSessionDelete(session);
                }
            });
        }
    }
}
