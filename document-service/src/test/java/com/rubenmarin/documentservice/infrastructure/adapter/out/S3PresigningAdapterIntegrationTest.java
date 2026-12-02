package com.rubenmarin.documentservice.infrastructure.adapter.out;

import com.rubenmarin.documentservice.infrastructure.config.AwsProperties;
import com.rubenmarin.documentservice.support.LocalStackTestSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.localstack.LocalStackContainer;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

@Testcontainers
class S3PresigningAdapterIntegrationTest {

    private static final String BUCKET = "document-platform";
    private static final String CONTENT_TYPE = "application/pdf";
    private static final Duration EXPIRATION = Duration.ofMinutes(5);
    private static final byte[] CONTENT = "Test document content".getBytes(StandardCharsets.UTF_8);

    @Container
    private static final LocalStackContainer localStack =
            LocalStackTestSupport.createContainer();

    private static S3Client s3Client;
    private static S3Presigner s3Presigner;
    private static S3PresigningAdapter s3PresigningAdapter;
    private static HttpClient httpClient;

    @BeforeAll
    static void setUp() {

        AwsProperties properties = LocalStackTestSupport.createAwsProperties(localStack, BUCKET);
        s3Client = LocalStackTestSupport.createS3Client(properties);
        s3Presigner = LocalStackTestSupport.createS3Presigner(properties);

        s3Client.createBucket(
                CreateBucketRequest.builder()
                        .bucket(BUCKET)
                        .build()
        );

        s3PresigningAdapter = new S3PresigningAdapter(
                s3Presigner,
                properties
        );

        httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @AfterAll
    static void tearDown() {

        if (httpClient != null) {
            httpClient.close();
        }

        if (s3Presigner != null) {
            s3Presigner.close();
        }

        if (s3Client != null) {
            s3Client.close();
        }
    }

    // =========================================================
    // Presigned download
    // =========================================================

    @Test
    void shouldDownloadDocumentUsingPresignedUri() throws IOException, InterruptedException {

        // Given
        String key = createKey("invoice.pdf");
        uploadDocument(key);

        // When
        URI presignedUri = s3PresigningAdapter.presignDownload(key, EXPIRATION);

        HttpResponse<byte[]> response = executeGet(presignedUri);

        // Then
        Assertions.assertEquals(200, response.statusCode());

        Assertions.assertArrayEquals(CONTENT, response.body());

        Assertions.assertEquals(
                CONTENT_TYPE,
                response.headers()
                        .firstValue("Content-Type")
                        .orElseThrow()
        );
    }

    @Test
    void shouldGenerateUriWithExpectedSignatureParameters() {

        // Given
        String key = createKey("invoice.pdf");
        uploadDocument(key);

        // When
        URI presignedUri = s3PresigningAdapter.presignDownload(key, EXPIRATION);

        // Then
        Assertions.assertNotNull(presignedUri);
        Assertions.assertNotNull(presignedUri.getHost());
        Assertions.assertNotNull(presignedUri.getRawQuery());

        String query = presignedUri.getRawQuery();

        Assertions.assertTrue(query.contains("X-Amz-Algorithm=AWS4-HMAC-SHA256"));
        Assertions.assertTrue(query.contains("X-Amz-Credential="));
        Assertions.assertTrue(query.contains("X-Amz-Date="));
        Assertions.assertTrue(query.contains("X-Amz-Expires=300"));
        Assertions.assertTrue(query.contains("X-Amz-SignedHeaders="));
        Assertions.assertTrue(query.contains("X-Amz-Signature="));
        Assertions.assertEquals("/" + BUCKET + "/" + key, presignedUri.getPath());
    }

    @ParameterizedTest
    @ValueSource(longs = {
            60L,
            300L,
            900L,
            3600L
    })
    void shouldGenerateUriWithRequestedExpiration(long expirationSeconds) {

        // Given
        String key = createKey("invoice.pdf");
        uploadDocument(key);

        Duration expiration = Duration.ofSeconds(expirationSeconds);

        // When
        URI presignedUri = s3PresigningAdapter.presignDownload(key, expiration);
        // Then
        Assertions.assertTrue(presignedUri.getRawQuery().contains("X-Amz-Expires=" + expirationSeconds));
    }

    // =========================================================
    // Filename encoding
    // =========================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "my document.pdf",
            "facturación.pdf",
            "facturación diciembre 2026.pdf",
            "document+invoice.pdf",
            "document#invoice.pdf",
            "document%invoice.pdf",
            "document&invoice.pdf",
            "document?invoice.pdf",
            "document.tar.gz"
    })
    void shouldDownloadDocumentWithSpecialCharactersInFilename(String filename) throws IOException, InterruptedException {

        // Given
        String key = createKey(filename);
        uploadDocument(key);

        // When
        URI presignedUri = s3PresigningAdapter.presignDownload(key, EXPIRATION);

        HttpResponse<byte[]> response = executeGet(presignedUri);

        // Then
        Assertions.assertEquals("/" + BUCKET + "/" + key, presignedUri.getPath());
        Assertions.assertEquals(200, response.statusCode());
        Assertions.assertArrayEquals(CONTENT, response.body());
    }

    // =========================================================
    // Missing document
    // =========================================================

    @Test
    void shouldGeneratePresignedUriForNonExistingDocument() {

        // Given
        String key = createKey("non-existing.pdf");

        // When
        URI presignedUri = s3PresigningAdapter.presignDownload(key, EXPIRATION);

        // Then
        Assertions.assertNotNull(presignedUri);
        Assertions.assertNotNull(presignedUri.getRawQuery());
        Assertions.assertTrue(presignedUri.getRawQuery().contains("X-Amz-Signature="));
    }

    @Test
    void shouldReturnNotFoundWhenDownloadingNonExistingDocument() throws IOException, InterruptedException {

        // Given
        String key = createKey("non-existing.pdf");

        URI presignedUri = s3PresigningAdapter.presignDownload(key, EXPIRATION);

        // When
        HttpResponse<byte[]> response = executeGet(presignedUri);

        // Then
        Assertions.assertEquals(404, response.statusCode());
    }

    // =========================================================
    // Signature validation
    // =========================================================

    @Test
    void shouldRejectPresignedUriWithModifiedSignature() throws IOException, InterruptedException {

        // Given
        String key = createKey("invoice.pdf");
        uploadDocument(key);

        URI presignedUri = s3PresigningAdapter.presignDownload(key, EXPIRATION);

        String modifiedUrl = presignedUri.toASCIIString()
                .replaceFirst(
                        "X-Amz-Signature=[^&]+",
                        "X-Amz-Signature=" + "0".repeat(64)
                );

        URI modifiedUri = URI.create(modifiedUrl);

        Assertions.assertNotEquals(presignedUri, modifiedUri);

        // When
        HttpResponse<byte[]> response = executeGet(modifiedUri);

        // Then
        Assertions.assertEquals(403, response.statusCode());
    }

    @Test
    void shouldRejectPresignedUriWithModifiedExpiration() throws IOException, InterruptedException {

        // Given
        String key = createKey("invoice.pdf");
        uploadDocument(key);

        URI presignedUri = s3PresigningAdapter.presignDownload(key, EXPIRATION);

        String modifiedUrl = presignedUri.toASCIIString()
                .replaceFirst(
                        "X-Amz-Expires=300(?=&|$)",
                        "X-Amz-Expires=3600"
                );

        URI modifiedUri = URI.create(modifiedUrl);

        Assertions.assertNotEquals(presignedUri, modifiedUri);

        // When
        HttpResponse<byte[]> response = executeGet(modifiedUri);

        // Then
        Assertions.assertEquals(403, response.statusCode());
    }

    @Test
    void shouldRejectPresignedUriWithModifiedDocumentKey() throws IOException, InterruptedException {

        // Given
        String originalKey = createKey("original.pdf");
        String anotherKey = createKey("another.pdf");

        uploadDocument(originalKey);
        uploadDocument(anotherKey);

        URI presignedUri = s3PresigningAdapter.presignDownload(originalKey, EXPIRATION);

        String modifiedUrl = presignedUri.toASCIIString()
                .replace(
                        "/" + BUCKET + "/" + originalKey,
                        "/" + BUCKET + "/" + anotherKey
                );

        URI modifiedUri = URI.create(modifiedUrl);

        Assertions.assertNotEquals(presignedUri, modifiedUri);

        // When
        HttpResponse<byte[]> response = executeGet(modifiedUri);

        // Then
        Assertions.assertEquals(403, response.statusCode());
    }

    // =========================================================
    // URL reuse
    // =========================================================

    @Test
    void shouldAllowMultipleDownloadsUsingSamePresignedUri() throws IOException, InterruptedException {

        // Given
        String key = createKey("invoice.pdf");
        uploadDocument(key);

        URI presignedUri = s3PresigningAdapter.presignDownload(key, EXPIRATION);

        // When
        HttpResponse<byte[]> firstResponse = executeGet(presignedUri);

        HttpResponse<byte[]> secondResponse = executeGet(presignedUri);

        // Then
        Assertions.assertEquals(200, firstResponse.statusCode());
        Assertions.assertEquals(200, secondResponse.statusCode());
        Assertions.assertArrayEquals(CONTENT, firstResponse.body());
        Assertions.assertArrayEquals(CONTENT, secondResponse.body());
    }

    // =========================================================
    // Helper methods
    // =========================================================

    private String createKey(String filename) {
        return "documents/" + UUID.randomUUID() + "/" + filename;
    }

    private void uploadDocument(String key) {

        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(BUCKET)
                .key(key)
                .contentType(CONTENT_TYPE)
                .contentLength((long) CONTENT.length)
                .build();

        s3Client.putObject(request, RequestBody.fromBytes(CONTENT));
    }

    private HttpResponse<byte[]> executeGet(URI uri) throws IOException, InterruptedException {

        HttpRequest request = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();

        return httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
    }
}