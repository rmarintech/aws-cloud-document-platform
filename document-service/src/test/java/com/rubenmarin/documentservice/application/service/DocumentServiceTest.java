package com.rubenmarin.documentservice.application.service;

import com.rubenmarin.documentservice.application.exception.InvalidDocumentException;
import com.rubenmarin.documentservice.application.model.DocumentContent;
import com.rubenmarin.documentservice.application.model.DocumentMetadata;
import com.rubenmarin.documentservice.application.port.out.DocumentStoragePort;
import com.rubenmarin.documentservice.application.validation.DocumentValidator;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

class DocumentServiceTest {

    private static final String VALID_FILENAME = "invoice.pdf";

    private static final String CONTENT_TYPE = "application/pdf";

    private static final String VALID_KEY = "documents/394acfd8-0a2e-4766-b8c0-7ea30f85fec1/invoice.pdf";

    private static final String INVALID_KEY = "documents/123/invoice.pdf";

    private static final byte[] CONTENT =
            "Test document".getBytes(StandardCharsets.UTF_8);

    private DocumentStoragePort documentStoragePort;
    private DocumentService documentService;

    @BeforeEach
    void setUp() {
        documentStoragePort = Mockito.mock(DocumentStoragePort.class);
        documentService = new DocumentService(documentStoragePort);
    }

    // =========================================================
    // Upload
    // =========================================================

    @Test
    void shouldUploadDocumentAndReturnGeneratedKey() {

        // Given
        long contentLength = CONTENT.length;
        InputStream content = createContent();

        // When
        String key = documentService.upload(
                VALID_FILENAME,
                CONTENT_TYPE,
                contentLength,
                content
        );

        // Then
        Assertions.assertNotNull(key);
        Assertions.assertTrue(key.startsWith("documents/"));
        Assertions.assertTrue(key.endsWith("/" + VALID_FILENAME));

        Assertions.assertDoesNotThrow(() -> DocumentValidator.validateKey(key));

        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);

        Mockito.verify(documentStoragePort, Mockito.times(1)).upload(
                keyCaptor.capture(),
                Mockito.eq(CONTENT_TYPE),
                Mockito.eq(contentLength),
                Mockito.same(content)
        );

        Assertions.assertEquals(key, keyCaptor.getValue());

        Mockito.verifyNoMoreInteractions(documentStoragePort);
    }

    @Test
    void shouldGenerateDifferentKeysForSameFilename() {

        // When
        String firstKey = documentService.upload(
                VALID_FILENAME,
                CONTENT_TYPE,
                CONTENT.length,
                createContent()
        );

        String secondKey = documentService.upload(
                VALID_FILENAME,
                CONTENT_TYPE,
                CONTENT.length,
                createContent()
        );

        // Then
        Assertions.assertNotEquals(firstKey, secondKey);

        Mockito.verify(documentStoragePort, Mockito.times(2)).upload(
                Mockito.anyString(),
                Mockito.eq(CONTENT_TYPE),
                Mockito.eq((long) CONTENT.length),
                Mockito.any(InputStream.class)
        );

        Mockito.verifyNoMoreInteractions(documentStoragePort);
    }

    @Test
    void shouldPropagateExceptionWhenStorageFails() {

        // Given
        InputStream content = createContent();

        RuntimeException expectedException = new RuntimeException("Storage unavailable");

        Mockito.doThrow(expectedException)
                .when(documentStoragePort)
                .upload(
                        Mockito.anyString(),
                        Mockito.eq(CONTENT_TYPE),
                        Mockito.eq((long) CONTENT.length),
                        Mockito.same(content)
                );

        // When
        RuntimeException actualException = Assertions.assertThrows(
                RuntimeException.class,
                () -> documentService.upload(
                        VALID_FILENAME,
                        CONTENT_TYPE,
                        CONTENT.length,
                        content
                )
        );

        // Then
        Assertions.assertSame(expectedException, actualException);

        Mockito.verify(documentStoragePort, Mockito.times(1)).upload(
                Mockito.anyString(),
                Mockito.eq(CONTENT_TYPE),
                Mockito.eq((long) CONTENT.length),
                Mockito.same(content)
        );

        Mockito.verifyNoMoreInteractions(documentStoragePort);
    }

    @Test
    void shouldNotUploadDocumentWhenFilenameIsInvalid() {

        // Given
        String invalidFilename = "../invoice.pdf";
        InputStream content = createContent();

        // When
        InvalidDocumentException exception = Assertions.assertThrows(
                InvalidDocumentException.class,
                () -> documentService.upload(
                        invalidFilename,
                        CONTENT_TYPE,
                        CONTENT.length,
                        content
                )
        );

        // Then
        Assertions.assertEquals("Filename contains invalid characters", exception.getMessage());

        Mockito.verifyNoInteractions(documentStoragePort);
    }

    @Test
    void shouldNotUploadDocumentWhenContentLengthIsInvalid() {

        // Given
        long invalidContentLength = 0L;
        InputStream content = createContent();

        // When
        InvalidDocumentException exception = Assertions.assertThrows(
                InvalidDocumentException.class,
                () -> documentService.upload(
                        VALID_FILENAME,
                        CONTENT_TYPE,
                        invalidContentLength,
                        content
                )
        );

        // Then
        Assertions.assertEquals("Content length must be greater than 0", exception.getMessage());

        Mockito.verifyNoInteractions(documentStoragePort);
    }

    @Test
    void shouldNotUploadDocumentWhenContentIsNull() {

        // When
        InvalidDocumentException exception = Assertions.assertThrows(
                InvalidDocumentException.class,
                () -> documentService.upload(
                        VALID_FILENAME,
                        CONTENT_TYPE,
                        CONTENT.length,
                        null
                )
        );

        // Then
        Assertions.assertEquals("Content must not be null", exception.getMessage());

        Mockito.verifyNoInteractions(documentStoragePort);
    }

    // =========================================================
    // Download
    // =========================================================

    @Test
    void shouldDownloadDocumentSuccessfully() {

        // Given
        InputStream content = Mockito.mock(InputStream.class);

        DocumentContent expectedDocument = new DocumentContent(
                content,
                CONTENT_TYPE,
                1024L
        );

        Mockito.when(documentStoragePort.download(VALID_KEY))
                .thenReturn(expectedDocument);

        // When
        DocumentContent actualDocument = documentService.download(VALID_KEY);

        // Then
        Assertions.assertSame(expectedDocument, actualDocument);

        Mockito.verify(documentStoragePort, Mockito.times(1)).download(VALID_KEY);

        Mockito.verifyNoMoreInteractions(documentStoragePort);
    }

    @Test
    void shouldPropagateExceptionWhenDownloadFails() {

        // Given
        RuntimeException expectedException = new RuntimeException("Error downloading document");

        Mockito.when(documentStoragePort.download(VALID_KEY)).thenThrow(expectedException);

        // When
        RuntimeException actualException = Assertions.assertThrows(
                RuntimeException.class,
                () -> documentService.download(VALID_KEY)
        );

        // Then
        Assertions.assertSame(expectedException, actualException);

        Mockito.verify(documentStoragePort, Mockito.times(1)).download(VALID_KEY);

        Mockito.verifyNoMoreInteractions(documentStoragePort);
    }

    @Test
    void shouldNotDownloadDocumentWhenKeyIsInvalid() {

        // When
        InvalidDocumentException exception = Assertions.assertThrows(
                InvalidDocumentException.class,
                () -> documentService.download(INVALID_KEY)
        );

        // Then
        Assertions.assertEquals("Invalid UUID", exception.getMessage());

        Mockito.verifyNoInteractions(documentStoragePort);
    }

    // =========================================================
    // Metadata
    // =========================================================

    @Test
    void shouldRetrieveDocumentMetadataSuccessfully() {

        // Given
        DocumentMetadata expectedMetadata = new DocumentMetadata(
                VALID_KEY,
                CONTENT_TYPE,
                1024L,
                Instant.parse("2026-11-30T10:00:00Z"),
                "test-etag"
        );

        Mockito.when(documentStoragePort.getMetadata(VALID_KEY))
                .thenReturn(expectedMetadata);

        // When
        DocumentMetadata actualMetadata = documentService.getMetadata(VALID_KEY);

        // Then
        Assertions.assertSame(expectedMetadata, actualMetadata);

        Mockito.verify(documentStoragePort, Mockito.times(1))
                .getMetadata(VALID_KEY);

        Mockito.verifyNoMoreInteractions(documentStoragePort);
    }

    @Test
    void shouldPropagateExceptionWhenMetadataRetrievalFails() {

        // Given
        RuntimeException expectedException = new RuntimeException("Error retrieving document metadata");

        Mockito.when(documentStoragePort.getMetadata(VALID_KEY)).thenThrow(expectedException);

        // When
        RuntimeException actualException = Assertions.assertThrows(
                RuntimeException.class,
                () -> documentService.getMetadata(VALID_KEY)
        );

        // Then
        Assertions.assertSame(expectedException, actualException);

        Mockito.verify(documentStoragePort, Mockito.times(1)).getMetadata(VALID_KEY);

        Mockito.verifyNoMoreInteractions(documentStoragePort);
    }

    @Test
    void shouldNotGetMetadataWhenKeyIsInvalid() {

        // When
        InvalidDocumentException exception = Assertions.assertThrows(
                InvalidDocumentException.class,
                () -> documentService.getMetadata(INVALID_KEY)
        );

        // Then
        Assertions.assertEquals("Invalid UUID", exception.getMessage());

        Mockito.verifyNoInteractions(documentStoragePort);
    }

    // =========================================================
    // Delete
    // =========================================================

    @Test
    void shouldDeleteDocumentSuccessfully() {

        // When
        documentService.delete(VALID_KEY);

        // Then
        Mockito.verify(documentStoragePort, Mockito.times(1)).delete(VALID_KEY);

        Mockito.verifyNoMoreInteractions(documentStoragePort);
    }

    @Test
    void shouldPropagateExceptionWhenDeleteFails() {

        // Given
        RuntimeException expectedException = new RuntimeException("Error deleting document");

        Mockito.doThrow(expectedException)
                .when(documentStoragePort)
                .delete(VALID_KEY);

        // When
        RuntimeException actualException = Assertions.assertThrows(
                RuntimeException.class,
                () -> documentService.delete(VALID_KEY)
        );

        // Then
        Assertions.assertSame(expectedException, actualException);

        Mockito.verify(documentStoragePort, Mockito.times(1)).delete(VALID_KEY);

        Mockito.verifyNoMoreInteractions(documentStoragePort);
    }

    @Test
    void shouldNotDeleteDocumentWhenKeyIsInvalid() {

        // When
        InvalidDocumentException exception = Assertions.assertThrows(
                InvalidDocumentException.class,
                () -> documentService.delete(INVALID_KEY)
        );

        // Then
        Assertions.assertEquals("Invalid UUID", exception.getMessage());

        Mockito.verifyNoInteractions(documentStoragePort);
    }

    // =========================================================
    // Helper methods
    // =========================================================

    private InputStream createContent() {
        return new ByteArrayInputStream(CONTENT);
    }
}