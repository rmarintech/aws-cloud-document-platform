package com.rubenmarin.documentservice.application.model;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;


class DocumentContentTest {

    @Test
    void shouldCloseInputStream() throws IOException {

        // Given
        InputStream content = Mockito.mock(InputStream.class);

        DocumentContent document = new DocumentContent(
                content,
                "application/pdf",
                1024L
        );

        // When
        document.close();

        // Then
        Mockito.verify(content).close();
    }

    @Test
    void shouldCloseInputStreamOnlyOnce() throws IOException {
        // Given
        InputStream content = Mockito.mock(InputStream.class);

        DocumentContent document = new DocumentContent(
                content,
                "application/pdf",
                1024L
        );

        // When
        document.close();
        document.close();
        document.close();

        // Then
        Mockito.verify(content, Mockito.times(1)).close();
    }

    @Test
    void shouldCloseInputStreamOnlyOnceWhenCalledConcurrently()
            throws Exception {

        // Given
        InputStream content = Mockito.mock(InputStream.class);

        DocumentContent document = new DocumentContent(
                content,
                "application/pdf",
                1024L
        );

        int threadCount = 10;

        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);

        try (ExecutorService executorService = Executors.newFixedThreadPool(threadCount)) {

            List<Future<Void>> futures = new ArrayList<>();

            // When
            for (int i = 0; i < threadCount; i++) {

                futures.add(executorService.submit(() -> {
                    readyLatch.countDown();
                    startLatch.await();

                    document.close();

                    return null;
                }));
            }

            boolean allThreadsReady = readyLatch.await(5, TimeUnit.SECONDS);

            startLatch.countDown();

            Assertions.assertTrue(allThreadsReady);

            for (Future<Void> future : futures) {
                future.get(5, TimeUnit.SECONDS);
            }
        }

        // Then
        Mockito.verify(content, Mockito.times(1)).close();
    }

    @Test
    void shouldPropagateIOExceptionWhenClosing() throws IOException {

        // Given
        InputStream content = Mockito.mock(InputStream.class);

        IOException expectedException = new IOException("Error closing input stream");

        Mockito.doThrow(expectedException).when(content).close();

        DocumentContent document = new DocumentContent(
                content,
                "application/pdf",
                1024L
        );

        // When
        IOException actualException = Assertions.assertThrows(
                IOException.class,
                () -> document.close()
        );

        // Then
        Assertions.assertSame(expectedException, actualException);
        Mockito.verify(content, Mockito.times(1)).close();
    }
}
