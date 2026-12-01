package com.rubenmarin.documentservice.infrastructure.adapter.out.exception;

import com.rubenmarin.documentservice.application.exception.DocumentNotFoundException;
import com.rubenmarin.documentservice.application.exception.DocumentStorageException;
import com.rubenmarin.documentservice.application.exception.DocumentStorageUnavailableException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import software.amazon.awssdk.core.exception.ApiCallAttemptTimeoutException;
import software.amazon.awssdk.core.exception.ApiCallTimeoutException;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

class S3ExceptionTranslatorTest {

    private static final String DOCUMENT_KEY = "documents/123/invoice.pdf";
    private static final String GET_OBJECT = "GetObject";

    @Test
    void shouldTranslateNoSuchKeyException() {
        // Given
        NoSuchKeyException exception = Mockito.mock(NoSuchKeyException.class);
        // When
        RuntimeException result = S3ExceptionTranslator.translate(
                GET_OBJECT,
                DOCUMENT_KEY,
                exception
        );
        // Then
        Assertions.assertInstanceOf(DocumentNotFoundException.class, result);
        Assertions.assertSame(exception, result.getCause());
        Assertions.assertEquals("Document not found: " + DOCUMENT_KEY, result.getMessage());
    }

    @Test
    void shouldTranslateNoSuchBucketException() {
        // Given
        NoSuchBucketException exception = Mockito.mock(NoSuchBucketException.class);

        Mockito.when(exception.statusCode()).thenReturn(404);
        // When
        RuntimeException result = S3ExceptionTranslator.translate(
                GET_OBJECT,
                DOCUMENT_KEY,
                exception
        );
        // Then
        Assertions.assertEquals(DocumentStorageException.class, result.getClass());
        Assertions.assertSame(exception, result.getCause());
    }

    @ParameterizedTest
    @ValueSource(strings = {"GetObject", "HeadObject"})
    void shouldTranslateNotFoundForReadOperations(String operation) {
        // Given
        S3Exception exception = createS3Exception(404);
        // When
        RuntimeException result = S3ExceptionTranslator.translate(
                operation,
                DOCUMENT_KEY,
                exception
        );
        // Then
        Assertions.assertInstanceOf(DocumentNotFoundException.class, result);
        Assertions.assertSame(exception, result.getCause());
        Assertions.assertEquals("Document not found: " + DOCUMENT_KEY, result.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"PutObject", "DeleteObject"})
    void shouldTranslateNotFoundForWriteOperations(String operation) {
        // Given
        S3Exception exception = createS3Exception(404);
        // When
        RuntimeException result = S3ExceptionTranslator.translate(
                operation,
                DOCUMENT_KEY,
                exception
        );
        // Then
        Assertions.assertEquals(DocumentStorageException.class, result.getClass());
        Assertions.assertSame(exception, result.getCause());
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 500, 502, 503, 504})
    void shouldTranslateStorageUnavailableStatusCodes(int statusCode) {
        // Given
        S3Exception exception = createS3Exception(statusCode);
        // When
        RuntimeException result = S3ExceptionTranslator.translate(
                GET_OBJECT,
                DOCUMENT_KEY,
                exception
        );
        // Then
        Assertions.assertInstanceOf(DocumentStorageUnavailableException.class, result);
        Assertions.assertSame(exception, result.getCause());
        Assertions.assertEquals(buildExpectedMessage(GET_OBJECT), result.getMessage());
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403, 405, 409, 412, 501})
    void shouldTranslateOtherStatusCodesToStorageException(int statusCode) {
        // Given
        S3Exception exception = createS3Exception(statusCode);
        // When
        RuntimeException result = S3ExceptionTranslator.translate(
                GET_OBJECT,
                DOCUMENT_KEY,
                exception
        );
        // Then
        Assertions.assertEquals(DocumentStorageException.class, result.getClass());
        Assertions.assertSame(exception, result.getCause());
        Assertions.assertEquals(buildExpectedMessage(GET_OBJECT), result.getMessage());
    }

    @Test
    void shouldTranslateApiCallTimeoutException() {
        // Given
        ApiCallTimeoutException exception = Mockito.mock(ApiCallTimeoutException.class);
        // When
        RuntimeException result = S3ExceptionTranslator.translate(
                GET_OBJECT,
                DOCUMENT_KEY,
                exception
        );
        // Then
        Assertions.assertInstanceOf(DocumentStorageUnavailableException.class, result);
        Assertions.assertSame(exception, result.getCause());
    }

    @Test
    void shouldTranslateApiCallAttemptTimeoutException() {
        // Given
        ApiCallAttemptTimeoutException exception = Mockito.mock(ApiCallAttemptTimeoutException.class);
        // When
        RuntimeException result = S3ExceptionTranslator.translate(
                GET_OBJECT,
                DOCUMENT_KEY,
                exception
        );
        // Then
        Assertions.assertInstanceOf(DocumentStorageUnavailableException.class, result);
        Assertions.assertSame(exception, result.getCause());
    }

    @Test
    void shouldTranslateConnectException() {
        // Given
        SdkClientException exception = SdkClientException.builder()
                .message("Connection refused")
                .cause(new ConnectException("Connection refused"))
                .build();
        // When
        RuntimeException result = S3ExceptionTranslator.translate(
                GET_OBJECT,
                DOCUMENT_KEY,
                exception
        );
        // Then
        Assertions.assertInstanceOf(DocumentStorageUnavailableException.class, result);
        Assertions.assertSame(exception, result.getCause());
    }

    @Test
    void shouldTranslateSocketTimeoutException() {
        // Given
        SdkClientException exception = SdkClientException.builder()
                .message("Socket timeout")
                .cause(new SocketTimeoutException("Read timed out"))
                .build();
        // When
        RuntimeException result = S3ExceptionTranslator.translate(
                GET_OBJECT,
                DOCUMENT_KEY,
                exception
        );
        // Then
        Assertions.assertInstanceOf(DocumentStorageUnavailableException.class, result);
        Assertions.assertSame(exception, result.getCause());
    }

    @Test
    void shouldTranslateUnknownHostException() {
        // Given
        SdkClientException exception = SdkClientException.builder()
                .message("Unknown host")
                .cause(new UnknownHostException("Unknown S3 host"))
                .build();
        // When
        RuntimeException result = S3ExceptionTranslator.translate(
                GET_OBJECT,
                DOCUMENT_KEY,
                exception
        );
        // Then
        Assertions.assertInstanceOf(DocumentStorageUnavailableException.class, result);
        Assertions.assertSame(exception, result.getCause());
    }

    @Test
    void shouldDetectConnectivityFailureInNestedCause() {
        // Given
        ConnectException connectException = new ConnectException("Connection refused");

        RuntimeException intermediateException =
                new RuntimeException(
                        "HTTP client error",
                        connectException
                );
        SdkClientException exception = SdkClientException.builder()
                .message("SDK client error")
                .cause(intermediateException)
                .build();
        // When
        RuntimeException result = S3ExceptionTranslator.translate(
                GET_OBJECT,
                DOCUMENT_KEY,
                exception
        );
        // Then
        Assertions.assertInstanceOf(DocumentStorageUnavailableException.class, result);
        Assertions.assertSame(exception, result.getCause());
    }

    @Test
    void shouldTranslateGenericSdkClientException() {
        // Given
        SdkClientException exception = SdkClientException.builder()
                .message("Unable to load credentials")
                .build();

        // When
        RuntimeException result = S3ExceptionTranslator.translate(
                GET_OBJECT,
                DOCUMENT_KEY,
                exception
        );

        // Then
        Assertions.assertEquals(DocumentStorageException.class, result.getClass());
        Assertions.assertSame(exception, result.getCause());
    }

    @Test
    void shouldTranslateSdkClientExceptionWithNonConnectivityCause() {
        // Given
        SdkClientException exception = SdkClientException.builder()
                .message("Invalid configuration")
                .cause(new IllegalArgumentException("Invalid endpoint"))
                .build();

        // When
        RuntimeException result = S3ExceptionTranslator.translate(
                GET_OBJECT,
                DOCUMENT_KEY,
                exception
        );

        // Then
        Assertions.assertEquals(DocumentStorageException.class, result.getClass());
        Assertions.assertSame(exception, result.getCause());
    }

    @ParameterizedTest
    @CsvSource({
            "PutObject, 503",
            "GetObject, 503",
            "HeadObject, 503",
            "DeleteObject, 503"
    })
    void shouldTranslateUnavailableExceptionForAllOperations(String operation, int statusCode) {
        // Given
        S3Exception exception = createS3Exception(statusCode);
        // When
        RuntimeException result = S3ExceptionTranslator.translate(
                operation,
                DOCUMENT_KEY,
                exception
        );
        // Then
        Assertions.assertInstanceOf(DocumentStorageUnavailableException.class, result);
        Assertions.assertSame(exception, result.getCause());
        Assertions.assertEquals(buildExpectedMessage(operation), result.getMessage());
    }

    private S3Exception createS3Exception(int statusCode) {
        S3Exception exception = Mockito.mock(S3Exception.class);
        Mockito.when(exception.statusCode()).thenReturn(statusCode);
        return exception;
    }

    private String buildExpectedMessage(String operation) {
        return "S3 operation failed: " + operation + ", key: " + DOCUMENT_KEY;
    }
}