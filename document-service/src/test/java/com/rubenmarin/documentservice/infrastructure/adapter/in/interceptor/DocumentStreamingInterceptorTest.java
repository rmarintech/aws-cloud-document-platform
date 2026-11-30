package com.rubenmarin.documentservice.infrastructure.adapter.in.interceptor;

import com.rubenmarin.documentservice.application.model.DocumentContent;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.web.context.request.NativeWebRequest;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.Callable;

class DocumentStreamingInterceptorTest {

    @Test
    void shouldCloseDocumentAfterCompletion() throws IOException {

        // Given
        InputStream content = Mockito.mock(InputStream.class);

        DocumentContent documentContent = new DocumentContent(
                content,
                "application/pdf",
                1024L
        );

        DocumentStreamingInterceptor interceptor = new DocumentStreamingInterceptor(documentContent);

        NativeWebRequest request = Mockito.mock(NativeWebRequest.class);

        Callable<Void> task = () -> null;

        // When
        interceptor.afterCompletion(request, task);

        // Then
        Mockito.verify(content).close();
    }

    @Test
    void shouldNotPropagateIOException() throws IOException {

        // Given
        InputStream content = Mockito.mock(InputStream.class);

        Mockito.doThrow(new IOException("Error closing input stream"))
                .when(content).close();

        DocumentContent documentContent = new DocumentContent(
                content,
                "application/pdf",
                1024L
        );

        DocumentStreamingInterceptor interceptor = new DocumentStreamingInterceptor(documentContent);

        NativeWebRequest request = Mockito.mock(NativeWebRequest.class);

        Callable<Void> task = () -> null;

        // When & Then
        Assertions.assertDoesNotThrow(() -> interceptor.afterCompletion(request, task));

        Mockito.verify(content).close();
    }

    @Test
    void shouldNotCloseInputStreamTwice() throws IOException {

        // Given
        InputStream content = Mockito.mock(InputStream.class);

        DocumentContent documentContent = new DocumentContent(
                content,
                "application/pdf",
                1024L
        );

        DocumentStreamingInterceptor interceptor = new DocumentStreamingInterceptor(documentContent);

        NativeWebRequest request = Mockito.mock(NativeWebRequest.class);

        Callable<Void> task = () -> null;

        // When
        documentContent.close();

        interceptor.afterCompletion(request, task);

        // Then
        Mockito.verify(content, Mockito.times(1)).close();
    }
}