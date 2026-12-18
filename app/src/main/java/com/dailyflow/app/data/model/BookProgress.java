package com.dailyflow.app.data.model;

import com.dailyflow.app.data.entity.ReadingBookEntity;

/** Derived progress for one book. Never persisted: it is recomputed from sessions. */
public class BookProgress {

    public final ReadingBookEntity book;
    public final int currentPage;
    public final int pagesRead;
    public final int percent;
    public final int sessionCount;

    public BookProgress(ReadingBookEntity book, int currentPage, int pagesRead,
                        int percent, int sessionCount) {
        this.book = book;
        this.currentPage = currentPage;
        this.pagesRead = pagesRead;
        this.percent = percent;
        this.sessionCount = sessionCount;
    }

    public boolean isFinished() {
        return book != null && book.totalPages > 0 && currentPage >= book.totalPages;
    }
}
