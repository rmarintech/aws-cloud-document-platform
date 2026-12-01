package com.rubenmarin.documentservice.infrastructure.adapter.out;

import com.rubenmarin.documentservice.application.exception.DocumentNotFoundException;
import com.rubenmarin.documentservice.application.model.DocumentContent;
import com.rubenmarin.documentservice.application.model.DocumentMetadata;
import com.rubenmarin.documentservice.infrastructure.config.AwsProperties;
import com.rubenmarin.documentservice.support.LocalStackTestSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.localstack.LocalStackContainer;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Testcontainers
class S3StorageAdapterIntegrationTest {

    private static final String BUCKET = "document-platform";

    @Container
    private static final LocalStackContainer localStack = LocalStackTestSupport.createContainer();

    private static S3Client s3Client;
    private static S3StorageAdapter s3StorageAdapter;

    @BeforeAll
    static void setUp() {

        AwsProperties properties = LocalStackTestSupport.createAwsProperties(localStack, BUCKET);

        s3Client = LocalStackTestSupport.createS3Client(properties);

        s3Client.createBucket(
                CreateBucketRequest.builder()
                        .bucket(BUCKET)
                        .build()
        );
        s3StorageAdapter = new S3StorageAdapter(s3Client, properties);
    }

    @AfterAll
    static void tearDown() {
        if (s3Client != null) {
            s3Client.close();
        }
    }

    @Test
    void shouldUploadAndStoreDocumentInS3() {
        // Given
        String key = "documents/123/invoice.txt";
        String contentType = "text/plain";

        byte[] originalContent = "Test document stored in S3".getBytes(StandardCharsets.UTF_8);
        // When
        s3StorageAdapter.upload(
                key,
                contentType,
                originalContent.length,
                new ByteArrayInputStream(originalContent)
        );
        // Then
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(BUCKET)
                .key(key)
                .build();

        byte[] storedContent = s3Client.getObjectAsBytes(request).asByteArray();

        Assertions.assertArrayEquals(originalContent, storedContent);
    }

    @Test
    void shouldDownloadDocumentFromS3() throws IOException {
        // Given
        String key = "documents/" + UUID.randomUUID() + "/invoice.pdf";
        String contentType = "application/pdf";

        byte[] expectedContent = "Integration test document".getBytes(StandardCharsets.UTF_8);

        s3StorageAdapter.upload(
                key,
                contentType,
                expectedContent.length,
                new ByteArrayInputStream(expectedContent)
        );
        // When
        try (DocumentContent document = s3StorageAdapter.download(key)) {
            // Then
            Assertions.assertEquals(contentType, document.getContentType());
            Assertions.assertEquals(expectedContent.length, document.getContentLength());
            Assertions.assertArrayEquals(expectedContent, document.getContent().readAllBytes());
        }
    }

    @Test
    void shouldFailWhenDocumentDoesNotExist() {
        // Given
        String key = "documents/" + UUID.randomUUID() + "/nonexistent.pdf";
        // When
        DocumentNotFoundException exception = Assertions.assertThrows(
                DocumentNotFoundException.class,
                () -> s3StorageAdapter.download(key)
        );
        // Then
        assertDocumentNotFoundException(key, exception);
    }

    @Test
    void shouldRetrieveDocumentMetadataFromS3() {
        // Given
        String key = "documents/" + UUID.randomUUID() + "/invoice.pdf";
        String contentType = "application/pdf";

        byte[] data = "Integration test document".getBytes(StandardCharsets.UTF_8);

        s3StorageAdapter.upload(
                key,
                contentType,
                data.length,
                new ByteArrayInputStream(data)
        );
        // When
        DocumentMetadata metadata = s3StorageAdapter.getMetadata(key);
        // Then
        Assertions.assertEquals(key, metadata.key());
        Assertions.assertEquals(contentType, metadata.contentType());
        Assertions.assertEquals(data.length, metadata.contentLength());

        Assertions.assertNotNull(metadata.lastModified());
        Assertions.assertNotNull(metadata.eTag());
        Assertions.assertFalse(metadata.eTag().isBlank());
    }

    @Test
    void shouldFailWhenRetrievingMetadataOfNonexistentDocument() {
        // Given
        String key = "documents/" + UUID.randomUUID() + "/nonexistent.pdf";
        // When
        DocumentNotFoundException exception = Assertions.assertThrows(
                DocumentNotFoundException.class,
                () -> s3StorageAdapter.getMetadata(key)
        );
        // Then
        assertDocumentNotFoundException(key, exception);
    }

    @Test
    void shouldDeleteDocumentFromS3() {
        // Given
        String key = "documents/" + UUID.randomUUID() + "/invoice.pdf";
        String contentType = "application/pdf";

        byte[] data = "Integration test document".getBytes(StandardCharsets.UTF_8);

        s3StorageAdapter.upload(
                key,
                contentType,
                data.length,
                new ByteArrayInputStream(data)
        );

        DocumentMetadata metadata = s3StorageAdapter.getMetadata(key);

        Assertions.assertEquals(key, metadata.key());

        // When
        s3StorageAdapter.delete(key);

        // Then
        DocumentNotFoundException exception = Assertions.assertThrows(
                DocumentNotFoundException.class,
                () -> s3StorageAdapter.getMetadata(key)
        );

        assertDocumentNotFoundException(key, exception);
    }

    @Test
    void shouldDeleteDocumentIdempotently() {
        // Given
        String key = "documents/" + UUID.randomUUID() + "/invoice.pdf";
        String contentType = "application/pdf";

        byte[] data = "Integration test document".getBytes(StandardCharsets.UTF_8);

        s3StorageAdapter.upload(
                key,
                contentType,
                data.length,
                new ByteArrayInputStream(data)
        );
        // When & Then
        Assertions.assertDoesNotThrow(() -> s3StorageAdapter.delete(key));
        Assertions.assertDoesNotThrow(() -> s3StorageAdapter.delete(key));
        Assertions.assertDoesNotThrow(() -> s3StorageAdapter.delete(key));

        DocumentNotFoundException exception = Assertions.assertThrows(
                DocumentNotFoundException.class,
                () -> s3StorageAdapter.getMetadata(key)
        );

        assertDocumentNotFoundException(key, exception);
    }

    private void assertDocumentNotFoundException(String key, DocumentNotFoundException exception) {
        Assertions.assertEquals("Document not found: " + key, exception.getMessage());
        S3Exception cause = Assertions.assertInstanceOf(S3Exception.class, exception.getCause());
        Assertions.assertEquals(404, cause.statusCode());
    }
}