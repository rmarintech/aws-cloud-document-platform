package com.rubenmarin.documentservice.infrastructure.adapter.in.interceptor;

import com.rubenmarin.documentservice.application.model.DocumentContent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.async.CallableProcessingInterceptor;

import java.io.IOException;
import java.util.concurrent.Callable;

public final class DocumentStreamingInterceptor implements CallableProcessingInterceptor {

    private static final Logger log = LoggerFactory.getLogger(DocumentStreamingInterceptor.class);

    private final DocumentContent documentContent;

    public DocumentStreamingInterceptor(DocumentContent documentContent) {
        this.documentContent = documentContent;
    }

    /**
     *
     * Spring lo invoca cuando finaliza el procesamiento asíncrono,
     * incluyendo situaciones de timeout o errores de red.
     */
    @Override
    public <T> void afterCompletion(NativeWebRequest request, Callable<T> task) {
        try {
            documentContent.close();
        } catch (IOException exception) {
            log.warn("Error closing document content", exception);
        }
    }
}
