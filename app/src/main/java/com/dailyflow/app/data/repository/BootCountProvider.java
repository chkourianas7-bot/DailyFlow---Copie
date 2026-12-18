package com.dailyflow.app.data.repository;

/** Injected boot-count source so recovery can be tested without Android settings. */
public interface BootCountProvider {

    int currentBootCount();
}
