package com.rubenmarin.documentservice.infrastructure.adapter.out;

import com.rubenmarin.documentservice.application.exception.DocumentStorageException;
import com.rubenmarin.documentservice.application.exception.DocumentStorageUnavailableException;
import com.rubenmarin.documentservice.infrastructure.config.AwsProperties;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.time.Duration;

class S3PresigningAdapterTest {

    private static final String BUCKET = "document-platform";
    private static final String ENDPOINT = "http://localhost:4566";
    private static final String KEY = "documents/394acfd8-0a2e-4766-b8c0-7ea30f85fec1/invoice.pdf";
    private static final Duration EXPIRATION = Duration.ofMinutes(5);
    private static final URI PRESIGNED_URI = URI.create(ENDPOINT + "/" + BUCKET + "/" + KEY + "?X-Amz-Signature=test-signature");
    private static final String EXPECTED_ERROR_MESSAGE = "S3 operation failed: GetObjectPresign, key: " + KEY;

    private S3Presigner s3Presigner;
    private S3PresigningAdapter s3PresigningAdapter;

    @BeforeEach
    void setUp() {

        s3Presigner = Mockito.mock(S3Presigner.class);

        AwsProperties properties = new AwsProperties(
                "us-east-1",
                ENDPOINT,
                "test",
                "test",
                new AwsProperties.S3(BUCKET, true)
        );

        s3PresigningAdapter = new S3PresigningAdapter(s3Presigner, properties);
    }

    // =========================================================
    // Presigned download
    // =========================================================

    @Test
    void shouldGeneratePresignedDownloadUri() throws Exception {

        // Given
        mockPresignedUrl(PRESIGNED_URI.toURL());

        // When
        URI actualUri = s3PresigningAdapter.presignDownload(KEY, EXPIRATION);

        // Then
        Assertions.assertEquals(PRESIGNED_URI, actualUri);

        GetObjectPresignRequest capturedRequest = capturePresignRequest();

        Assertions.assertEquals(BUCKET, capturedRequest.getObjectRequest().bucket());
        Assertions.assertEquals(KEY, capturedRequest.getObjectRequest().key());
        Assertions.assertEquals(EXPIRATION, capturedRequest.signatureDuration());

        Mockito.verifyNoMoreInteractions(s3Presigner);
    }

    @ParameterizedTest
    @ValueSource(longs = {
            1L,
            60L,
            300L,
            900L,
            3600L,
            604800L
    })
    void shouldUseRequestedExpiration(long expirationSeconds) throws Exception {

        // Given
        Duration expiration = Duration.ofSeconds(expirationSeconds);

        mockPresignedUrl(PRESIGNED_URI.toURL());

        // When
        s3PresigningAdapter.presignDownload(KEY, expiration);

        // Then
        GetObjectPresignRequest capturedRequest = capturePresignRequest();

        Assertions.assertEquals(expiration, capturedRequest.signatureDuration());

        Mockito.verifyNoMoreInteractions(s3Presigner);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "invoice.pdf",
            "my document.pdf",
            "facturación.pdf",
            "document.tar.gz",
            "invoice-2026.pdf"
    })
    void shouldPreserveOriginalDocumentKey(String filename) throws Exception {

        // Given
        String key = "documents/394acfd8-0a2e-4766-b8c0-7ea30f85fec1/" + filename;

        mockPresignedUrl(PRESIGNED_URI.toURL());

        // When
        s3PresigningAdapter.presignDownload(key, EXPIRATION);

        // Then
        GetObjectPresignRequest capturedRequest = capturePresignRequest();

        Assertions.assertEquals(key, capturedRequest.getObjectRequest().key());
        Assertions.assertEquals(BUCKET, capturedRequest.getObjectRequest().bucket());

        Mockito.verifyNoMoreInteractions(s3Presigner);
    }

    @Test
    void shouldPreserveEncodedCharactersAndQueryParameters()            throws Exception {

        // Given
        URI expectedUri = URI.create(
                ENDPOINT + "/" + BUCKET
                        + "/documents/394acfd8-0a2e-4766-b8c0-7ea30f85fec1/"
                        + "facturaci%C3%B3n%202026.pdf"
                        + "?X-Amz-Algorithm=AWS4-HMAC-SHA256"
                        + "&X-Amz-Credential=test%2F20261202%2Fus-east-1"
                        + "%2Fs3%2Faws4_request"
                        + "&X-Amz-Date=20261202T100000Z"
                        + "&X-Amz-Expires=300"
                        + "&X-Amz-SignedHeaders=host"
                        + "&X-Amz-Signature=test-signature"
        );

        mockPresignedUrl(expectedUri.toURL());

        // When
        URI actualUri = s3PresigningAdapter.presignDownload(KEY, EXPIRATION);

        // Then
        Assertions.assertEquals(expectedUri, actualUri);

        Assertions.assertEquals(expectedUri.getRawPath(), actualUri.getRawPath());
        Assertions.assertEquals(expectedUri.getRawQuery(), actualUri.getRawQuery());

        Mockito.verify(s3Presigner).presignGetObject(Mockito.any(GetObjectPresignRequest.class));
        Mockito.verifyNoMoreInteractions(s3Presigner);
    }

    // =========================================================
    // SDK exception handling
    // =========================================================

    @Test
    void shouldTranslateSdkClientException() {

        // Given
        SdkClientException expectedException =
                SdkClientException.builder()
                        .message("Unable to resolve credentials")
                        .build();

        Mockito.when(s3Presigner.presignGetObject(Mockito.any(GetObjectPresignRequest.class)))
                .thenThrow(expectedException);

        // When
        DocumentStorageException actualException =
                Assertions.assertThrowsExactly(
                        DocumentStorageException.class,
                        () -> s3PresigningAdapter.presignDownload(
                                KEY,
                                EXPIRATION
                        )
                );

        // Then
        Assertions.assertEquals(EXPECTED_ERROR_MESSAGE, actualException.getMessage());
        Assertions.assertSame(expectedException, actualException.getCause());

        Mockito.verify(s3Presigner).presignGetObject(Mockito.any(GetObjectPresignRequest.class));
        Mockito.verifyNoMoreInteractions(s3Presigner);
    }

    @ParameterizedTest
    @ValueSource(ints = {
            400,
            401,
            403,
            404
    })
    void shouldTranslateNonRetryableS3Exception(int statusCode) {

        // Given
        S3Exception expectedException = createS3Exception(statusCode, "S3 operation failed");

        Mockito.when(s3Presigner.presignGetObject(Mockito.any(GetObjectPresignRequest.class))).thenThrow(expectedException);

        // When
        DocumentStorageException actualException =
                Assertions.assertThrowsExactly(
                        DocumentStorageException.class,
                        () -> s3PresigningAdapter.presignDownload(
                                KEY,
                                EXPIRATION
                        )
                );

        // Then
        Assertions.assertEquals(EXPECTED_ERROR_MESSAGE, actualException.getMessage());
        Assertions.assertSame(expectedException, actualException.getCause());

        Mockito.verify(s3Presigner).presignGetObject(Mockito.any(GetObjectPresignRequest.class));
        Mockito.verifyNoMoreInteractions(s3Presigner);
    }

    @ParameterizedTest
    @ValueSource(ints = {
            429,
            500,
            502,
            503,
            504
    })
    void shouldTranslateStorageUnavailableException(int statusCode) {

        // Given
        S3Exception expectedException = createS3Exception(statusCode, "Storage temporarily unavailable");

        Mockito.when(s3Presigner.presignGetObject(Mockito.any(GetObjectPresignRequest.class)))
                .thenThrow(expectedException);

        // When
        DocumentStorageUnavailableException actualException =
                Assertions.assertThrowsExactly(
                        DocumentStorageUnavailableException.class,
                        () -> s3PresigningAdapter.presignDownload(
                                KEY,
                                EXPIRATION
                        )
                );

        // Then
        Assertions.assertEquals(EXPECTED_ERROR_MESSAGE, actualException.getMessage());
        Assertions.assertSame(expectedException, actualException.getCause());

        Mockito.verify(s3Presigner).presignGetObject(Mockito.any(GetObjectPresignRequest.class));
        Mockito.verifyNoMoreInteractions(s3Presigner);
    }

    // =========================================================
    // URL to URI conversion
    // =========================================================

    @Test
    void shouldTranslateInvalidUriException() throws Exception {

        // Given
        URL invalidUrl = Mockito.mock(URL.class);

        URISyntaxException expectedException =
                new URISyntaxException(
                        "invalid uri",
                        "Invalid URI"
                );

        Mockito.when(invalidUrl.toURI()).thenThrow(expectedException);

        mockPresignedUrl(invalidUrl);

        // When
        DocumentStorageException actualException =
                Assertions.assertThrowsExactly(
                        DocumentStorageException.class,
                        () -> s3PresigningAdapter.presignDownload(
                                KEY,
                                EXPIRATION
                        )
                );

        // Then
        Assertions.assertEquals("Failed to convert presigned URL to URI", actualException.getMessage());
        Assertions.assertSame(expectedException, actualException.getCause());

        Mockito.verify(invalidUrl).toURI();
        Mockito.verify(s3Presigner).presignGetObject(Mockito.any(GetObjectPresignRequest.class));
        Mockito.verifyNoMoreInteractions(s3Presigner);
    }

    // =========================================================
    // Helper methods
    // =========================================================

    private void mockPresignedUrl(URL url) {

        PresignedGetObjectRequest presignedRequest = Mockito.mock(PresignedGetObjectRequest.class);

        Mockito.when(presignedRequest.url()).thenReturn(url);

        Mockito.when(s3Presigner.presignGetObject(Mockito.any(GetObjectPresignRequest.class)))
                .thenReturn(presignedRequest);
    }

    private GetObjectPresignRequest capturePresignRequest() {

        ArgumentCaptor<GetObjectPresignRequest> requestCaptor = ArgumentCaptor.forClass(GetObjectPresignRequest.class);

        Mockito.verify(s3Presigner).presignGetObject(requestCaptor.capture());

        return requestCaptor.getValue();
    }

    private S3Exception createS3Exception(int statusCode, String message) {

        S3Exception exception = Mockito.mock(S3Exception.class);

        Mockito.when(exception.statusCode()).thenReturn(statusCode);
        Mockito.when(exception.getMessage()).thenReturn(message);

        return exception;
    }
}