package com.rubenmarin.documentservice.application.exception;

public class DocumentNotFoundException extends RuntimeException {

    public  DocumentNotFoundException (String key, Throwable cause){
        super("Document not found: " + key, cause);
    }
}
