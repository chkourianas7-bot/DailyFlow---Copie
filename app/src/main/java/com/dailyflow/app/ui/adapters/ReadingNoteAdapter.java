package com.dailyflow.app.ui.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.ReadingNoteEntity;
import com.dailyflow.app.utils.DateUtils;

import java.util.ArrayList;
import java.util.List;

public class ReadingNoteAdapter
        extends RecyclerView.Adapter<ReadingNoteAdapter.NoteHolder> {

    public interface Listener {
        void onNoteClick(ReadingNoteEntity note);

        void onNoteDelete(ReadingNoteEntity note);
    }

    private final Listener listener;
    private final List<ReadingNoteEntity> items = new ArrayList<>();

    public ReadingNoteAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<ReadingNoteEntity> notes) {
        items.clear();
        if (notes != null) {
            items.addAll(notes);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public NoteHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_reading_note, parent, false);
        return new NoteHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull NoteHolder holder, int position) {
        holder.bind(items.get(position), listener);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class NoteHolder extends RecyclerView.ViewHolder {

        private final TextView page;
        private final TextView date;
        private final TextView content;
        private final ImageButton delete;

        NoteHolder(@NonNull View itemView) {
            super(itemView);
            page = itemView.findViewById(R.id.note_page);
            date = itemView.findViewById(R.id.note_date);
            content = itemView.findViewById(R.id.note_content);
            delete = itemView.findViewById(R.id.note_delete);
        }

        void bind(ReadingNoteEntity note, Listener listener) {
            if (note.pageNumber > 0) {
                page.setVisibility(View.VISIBLE);
                page.setText(itemView.getContext().getString(
                        R.string.reading_note_page_short, note.pageNumber));
                page.setBackground(ContextCompat.getDrawable(itemView.getContext(),
                        R.drawable.bg_pill));
            } else {
                page.setVisibility(View.GONE);
            }
            date.setText(DateUtils.formatMediumDate(DateUtils.parseDate(
                    note.updatedAt == null || note.updatedAt.length() < 10
                            ? null : note.updatedAt.substring(0, 10))));
            content.setText(note.content);
            itemView.setOnClickListener(view -> {
                if (listener != null) {
                    listener.onNoteClick(note);
                }
            });
            delete.setOnClickListener(view -> {
                if (listener != null) {
                    listener.onNoteDelete(note);
                }
            });
        }
    }
}
