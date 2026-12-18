package com.dailyflow.app.data.repository;

/**
 * Tiny asynchronous result contract. Callbacks always run on the main thread.
 */
public interface Callback<T> {

    void onSuccess(T result);

    default void onError(String message) {
    }
}
