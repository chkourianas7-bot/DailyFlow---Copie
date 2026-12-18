package com.dailyflow.app.data.backup;

/** A backup file could not be parsed or failed validation. */
public class BackupException extends Exception {

    public BackupException(String message) {
        super(message);
    }

    public BackupException(String message, Throwable cause) {
        super(message, cause);
    }
}
