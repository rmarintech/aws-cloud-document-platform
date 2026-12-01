package com.rubenmarin.documentservice.infrastructure.adapter.out;

import com.rubenmarin.documentservice.application.exception.DocumentNotFoundException;
import com.rubenmarin.documentservice.application.exception.DocumentStorageException;
import com.rubenmarin.documentservice.application.exception.DocumentStorageUnavailableException;
import com.rubenmarin.documentservice.application.model.DocumentContent;
import com.rubenmarin.documentservice.application.model.DocumentMetadata;
import com.rubenmarin.documentservice.infrastructure.config.AwsProperties;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.SdkHttpResponse;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;


class S3StorageAdapterTest {

    private S3Client s3Client;
    private S3StorageAdapter s3StorageAdapter;

    private static final String BUCKET = "document-platform";

    @BeforeEach
    void setUp() {
        s3Client = Mockito.mock(S3Client.class);

        AwsProperties properties = new AwsProperties(
                "us-east-1",
                "http://localhost:4566",
                "test",
                "test",
                new AwsProperties.S3(BUCKET, true)
        );

        s3StorageAdapter = new S3StorageAdapter(s3Client, properties);
    }

    @Test
    void shouldUploadDocumentToS3() {

        // Given
        String key = "documents/123/invoice.pdf";
        String contentType = "application/pdf";
        byte[] data = "Test document".getBytes(StandardCharsets.UTF_8);

        PutObjectResponse.Builder responseBuilder = PutObjectResponse.builder()
                .eTag("test-etag");

        responseBuilder.sdkHttpResponse(
                SdkHttpResponse.builder()
                        .statusCode(200)
                        .build()
        );

        PutObjectResponse response = responseBuilder.build();

        Mockito.when(s3Client.putObject(
                Mockito.any(PutObjectRequest.class),
                Mockito.any(RequestBody.class)
        )).thenReturn(response);

        // When
        s3StorageAdapter.upload(key, contentType, data.length, new ByteArrayInputStream(data));

        // Then
        ArgumentCaptor<PutObjectRequest> requestCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);

        ArgumentCaptor<RequestBody> bodyCaptor = ArgumentCaptor.forClass(RequestBody.class);

        Mockito.verify(s3Client, Mockito.times(1)).putObject(
                requestCaptor.capture(),
                bodyCaptor.capture()
        );

        PutObjectRequest request = requestCaptor.getValue();

        Assertions.assertEquals(BUCKET, request.bucket());
        Assertions.assertEquals(key, request.key());
        Assertions.assertEquals(contentType, request.contentType());
        Assertions.assertEquals((long) data.length, request.contentLength());

        Assertions.assertEquals(
                data.length,
                bodyCaptor.getValue().optionalContentLength().orElseThrow()
        );
    }

    @Test
    void shouldTranslateExceptionWhenS3UploadFails() {

        // Given
        String key = "documents/123/invoice.pdf";
        String contentType = "application/pdf";
        byte[] data = "Test document".getBytes(StandardCharsets.UTF_8);

        S3Exception exception = Mockito.mock(S3Exception.class);

        Mockito.when(exception.statusCode()).thenReturn(503);

        Mockito.when(s3Client.putObject(
                Mockito.any(PutObjectRequest.class),
                Mockito.any(RequestBody.class)
        )).thenThrow(exception);

        // When
        DocumentStorageUnavailableException result = Assertions.assertThrowsExactly(
                DocumentStorageUnavailableException.class,
                () -> s3StorageAdapter.upload(
                        key,
                        contentType,
                        data.length,
                        new ByteArrayInputStream(data)
                )
        );

        // Then
        Assertions.assertSame(exception, result.getCause());
        Assertions.assertEquals("S3 operation failed: PutObject, key: " + key, result.getMessage());

        Mockito.verify(s3Client, Mockito.times(1)).putObject(
                Mockito.any(PutObjectRequest.class),
                Mockito.any(RequestBody.class)
        );
    }

    @Test
    void shouldDownloadDocumentSuccessfully() throws IOException {

        // Given
        String key = "documents/123/invoice.pdf";
        String contentType = "application/pdf";

        byte[] expectedContent = "Sample document content".getBytes(StandardCharsets.UTF_8);

        GetObjectResponse getObjectResponse = GetObjectResponse.builder()
                .contentType(contentType)
                .contentLength((long) expectedContent.length)
                .build();

        ResponseInputStream<GetObjectResponse> responseInputStream =
                new ResponseInputStream<>(
                        getObjectResponse,
                        new ByteArrayInputStream(expectedContent)
                );

        Mockito.when(s3Client.getObject(Mockito.any(GetObjectRequest.class)))
                .thenReturn(responseInputStream);

        // When
        try (DocumentContent document = s3StorageAdapter.download(key)) {

            // Then
            Assertions.assertEquals(contentType, document.getContentType());
            Assertions.assertEquals(expectedContent.length, document.getContentLength());

            Assertions.assertArrayEquals(
                    expectedContent,
                    document.getContent().readAllBytes()
            );

            Assertions.assertSame(responseInputStream, document.getContent());
        }

        ArgumentCaptor<GetObjectRequest> requestCaptor = ArgumentCaptor.forClass(GetObjectRequest.class);

        Mockito.verify(s3Client).getObject(requestCaptor.capture());

        GetObjectRequest capturedRequest = requestCaptor.getValue();

        Assertions.assertEquals(BUCKET, capturedRequest.bucket());
        Assertions.assertEquals(key, capturedRequest.key());
    }

    @Test
    void shouldTranslateExceptionWhenS3DownloadFails() {

        // Given
        String key = "documents/123/invoice.pdf";

        S3Exception exception = Mockito.mock(S3Exception.class);

        Mockito.when(exception.statusCode()).thenReturn(503);

        Mockito.when(s3Client.getObject(Mockito.any(GetObjectRequest.class)))
                .thenThrow(exception);

        // When
        DocumentStorageUnavailableException result = Assertions.assertThrowsExactly(
                DocumentStorageUnavailableException.class,
                () -> s3StorageAdapter.download(key)
        );

        // Then
        Assertions.assertSame(exception, result.getCause());
        Assertions.assertEquals("S3 operation failed: GetObject, key: " + key, result.getMessage());

        Mockito.verify(s3Client, Mockito.times(1))
                .getObject(Mockito.any(GetObjectRequest.class));
    }

    @Test
    void shouldRetrieveDocumentMetadataSuccessfully() {

        // Given
        String key = "documents/123/invoice.pdf";
        String contentType = "application/pdf";
        long contentLength = 1024L;
        Instant lastModified = Instant.parse("2026-11-30T10:00:00Z");
        String eTag = "test-etag";

        HeadObjectResponse response = HeadObjectResponse.builder()
                .contentType(contentType)
                .contentLength(contentLength)
                .lastModified(lastModified)
                .eTag(eTag)
                .build();

        Mockito.when(s3Client.headObject(Mockito.any(HeadObjectRequest.class)))
                .thenReturn(response);

        // When
        DocumentMetadata metadata = s3StorageAdapter.getMetadata(key);

        // Then
        Assertions.assertEquals(key, metadata.key());
        Assertions.assertEquals(contentType, metadata.contentType());
        Assertions.assertEquals(contentLength, metadata.contentLength());
        Assertions.assertEquals(lastModified, metadata.lastModified());
        Assertions.assertEquals(eTag, metadata.eTag());

        ArgumentCaptor<HeadObjectRequest> requestCaptor = ArgumentCaptor.forClass(HeadObjectRequest.class);

        Mockito.verify(s3Client, Mockito.times(1)).headObject(requestCaptor.capture());

        HeadObjectRequest request = requestCaptor.getValue();

        Assertions.assertEquals(BUCKET, request.bucket());
        Assertions.assertEquals(key, request.key());
    }

    @Test
    void shouldTranslateExceptionWhenS3MetadataRetrievalFails() {

        // Given
        String key = "documents/123/invoice.pdf";

        S3Exception exception = Mockito.mock(S3Exception.class);

        Mockito.when(exception.statusCode()).thenReturn(404);

        Mockito.when(s3Client.headObject(Mockito.any(HeadObjectRequest.class)))
                .thenThrow(exception);

        // When
        DocumentNotFoundException result = Assertions.assertThrowsExactly(
                DocumentNotFoundException.class,
                () -> s3StorageAdapter.getMetadata(key)
        );

        // Then
        Assertions.assertSame(exception, result.getCause());
        Assertions.assertEquals("Document not found: " + key, result.getMessage());

        Mockito.verify(s3Client, Mockito.times(1))
                .headObject(Mockito.any(HeadObjectRequest.class));
    }

    @Test
    void shouldDeleteDocumentFromS3() {

        // Given
        String key = "documents/123/invoice.pdf";

        DeleteObjectResponse.Builder responseBuilder = DeleteObjectResponse.builder();

        responseBuilder.sdkHttpResponse(
                SdkHttpResponse.builder()
                        .statusCode(204)
                        .build()
        );

        DeleteObjectResponse response = responseBuilder.build();

        Mockito.when(s3Client.deleteObject(Mockito.any(DeleteObjectRequest.class)))
                .thenReturn(response);

        // When
        s3StorageAdapter.delete(key);

        // Then
        ArgumentCaptor<DeleteObjectRequest> requestCaptor = ArgumentCaptor.forClass(DeleteObjectRequest.class);

        Mockito.verify(s3Client, Mockito.times(1))
                .deleteObject(requestCaptor.capture());

        DeleteObjectRequest request = requestCaptor.getValue();

        Assertions.assertEquals(BUCKET, request.bucket());
        Assertions.assertEquals(key, request.key());
    }

    @Test
    void shouldTranslateExceptionWhenS3DeleteFails() {

        // Given
        String key = "documents/123/invoice.pdf";

        S3Exception exception = Mockito.mock(S3Exception.class);

        Mockito.when(exception.statusCode()).thenReturn(403);

        Mockito.when(s3Client.deleteObject(Mockito.any(DeleteObjectRequest.class)))
                .thenThrow(exception);

        // When
        DocumentStorageException result = Assertions.assertThrowsExactly(
                DocumentStorageException.class,
                () -> s3StorageAdapter.delete(key)
        );

        // Then
        Assertions.assertSame(exception, result.getCause());
        Assertions.assertEquals("S3 operation failed: DeleteObject, key: " + key, result.getMessage());

        Mockito.verify(s3Client, Mockito.times(1))
                .deleteObject(Mockito.any(DeleteObjectRequest.class));
    }
}