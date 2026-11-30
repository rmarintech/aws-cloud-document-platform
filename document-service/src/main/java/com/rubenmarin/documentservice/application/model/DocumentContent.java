package com.rubenmarin.documentservice.application.model;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicBoolean;


public final class DocumentContent implements AutoCloseable {

    private final InputStream content;
    private final String contentType;
    private final long contentLength;

    private final AtomicBoolean closed = new AtomicBoolean(false);

    public DocumentContent(
            InputStream content,
            String contentType,
            long contentLength
    ) {
        this.content = content;
        this.contentType = contentType;
        this.contentLength = contentLength;
    }


    @Override
    public void close() throws IOException {
        if (closed.compareAndSet(false, true)) {
            content.close();
        }
    }

    public InputStream getContent() {
        return content;
    }

    public String getContentType() {
        return contentType;
    }

    public long getContentLength() {
        return contentLength;
    }
}
