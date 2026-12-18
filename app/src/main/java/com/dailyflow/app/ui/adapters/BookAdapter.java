package com.dailyflow.app.ui.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.model.BookProgress;
import com.dailyflow.app.utils.ReadingUi;
import com.dailyflow.app.utils.UiUtils;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.List;

public class BookAdapter extends RecyclerView.Adapter<BookAdapter.BookHolder> {

    public interface Listener {
        void onBookClick(BookProgress item);
    }

    private final Listener listener;
    private final List<BookProgress> items = new ArrayList<>();

    public BookAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<BookProgress> books) {
        items.clear();
        if (books != null) {
            items.addAll(books);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public BookHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_reading_book, parent, false);
        return new BookHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull BookHolder holder, int position) {
        holder.bind(items.get(position), listener);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class BookHolder extends RecyclerView.ViewHolder {

        private final ImageView cover;
        private final TextView initial;
        private final TextView title;
        private final TextView author;
        private final TextView percent;
        private final TextView status;
        private final TextView pages;
        private final LinearProgressIndicator progress;

        BookHolder(@NonNull View itemView) {
            super(itemView);
            cover = itemView.findViewById(R.id.book_cover);
            initial = itemView.findViewById(R.id.book_initial);
            title = itemView.findViewById(R.id.book_title);
            author = itemView.findViewById(R.id.book_author);
            percent = itemView.findViewById(R.id.book_percent);
            status = itemView.findViewById(R.id.book_status);
            pages = itemView.findViewById(R.id.book_pages);
            progress = itemView.findViewById(R.id.book_progress);
        }

        void bind(BookProgress item, Listener listener) {
            title.setText(item.book.title);
            String authorText = item.book.author == null ? "" : item.book.author.trim();
            author.setText(authorText.isEmpty() ? item.book.category : authorText);
            percent.setText(itemView.getContext().getString(
                    R.string.reading_percent, item.percent));
            ReadingUi.styleStatus(itemView.getContext(), status, item.book.status);
            ReadingUi.bindCover(itemView.getContext(), cover, initial, item.book);
            pages.setText(ReadingUi.pagesLabel(itemView.getContext(),
                    item.currentPage, item.book.totalPages, item.pagesRead));
            UiUtils.setProgress(progress, item.percent);
            itemView.setOnClickListener(view -> {
                if (listener != null) {
                    listener.onBookClick(item);
                }
            });
        }
    }
}
