package com.rubenmarin.documentservice.application.exception;

public class DocumentStorageUnavailableException extends DocumentStorageException {
    public DocumentStorageUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
