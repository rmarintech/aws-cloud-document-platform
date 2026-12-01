package com.rubenmarin.documentservice.application.validation;

import com.rubenmarin.documentservice.application.exception.InvalidDocumentException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

class DocumentValidatorTest {

    private static final String VALID_UUID = "394acfd8-0a2e-4766-b8c0-7ea30f85fec1";

    private static final String VALID_FILENAME = "invoice.pdf";

    private static final byte[] CONTENT = {1, 2, 3};

    // =========================================================
    // Upload validation
    // =========================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "invoice.pdf",
            "my document.pdf",
            "facturación.pdf",
            "invoice-2026.pdf",
            "invoice_2026.pdf",
            "document",
            ".hidden",
            "document.tar.gz"
    })
    void shouldAcceptValidFilename(String filename) {

        Assertions.assertDoesNotThrow(
                () -> DocumentValidator.validateUpload(
                        filename,
                        CONTENT.length,
                        createContent()
                )
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            " ",
            "   ",
            "\t",
            "\n"
    })
    void shouldRejectMissingFilename(String filename) {

        InvalidDocumentException exception = Assertions.assertThrows(
                InvalidDocumentException.class,
                () -> DocumentValidator.validateUpload(
                        filename,
                        CONTENT.length,
                        createContent()
                )
        );

        Assertions.assertEquals("Filename must not be null or empty", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            ".",
            "..",
            "../invoice.pdf",
            "..\\invoice.pdf",
            "folder/invoice.pdf",
            "folder\\invoice.pdf",
            "/invoice.pdf",
            "\\invoice.pdf",
            "invoice.pdf/",
            "invoice.pdf\\",
            "invoice\n.pdf",
            "invoice\r.pdf",
            "invoice\t.pdf",
            "invoice\u0000.pdf",
            "invoice\u007F.pdf",
            "invoice\u0085.pdf"
    })
    void shouldRejectFilenameWithInvalidCharacters(String filename) {

        InvalidDocumentException exception = Assertions.assertThrows(
                InvalidDocumentException.class,
                () -> DocumentValidator.validateUpload(
                        filename,
                        CONTENT.length,
                        createContent()
                )
        );

        Assertions.assertEquals("Filename contains invalid characters", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(longs = {
            0L,
            -1L,
            -100L,
            Long.MIN_VALUE
    })
    void shouldRejectInvalidContentLength(long contentLength) {

        InvalidDocumentException exception = Assertions.assertThrows(
                InvalidDocumentException.class,
                () -> DocumentValidator.validateUpload(
                        VALID_FILENAME,
                        contentLength,
                        createContent()
                )
        );

        Assertions.assertEquals("Content length must be greater than 0", exception.getMessage());
    }

    @Test
    void shouldAcceptMinimumContentLength() {

        Assertions.assertDoesNotThrow(
                () -> DocumentValidator.validateUpload(
                        VALID_FILENAME,
                        1L,
                        new ByteArrayInputStream(new byte[]{1})
                )
        );
    }

    @Test
    void shouldRejectNullContent() {

        InvalidDocumentException exception = Assertions.assertThrows(
                InvalidDocumentException.class,
                () -> DocumentValidator.validateUpload(
                        VALID_FILENAME,
                        CONTENT.length,
                        null
                )
        );

        Assertions.assertEquals("Content must not be null", exception.getMessage());
    }

    @Test
    void shouldNotConsumeInputStreamDuringValidation() {

        ByteArrayInputStream content = new ByteArrayInputStream(CONTENT);

        DocumentValidator.validateUpload(VALID_FILENAME, CONTENT.length, content);

        Assertions.assertArrayEquals(CONTENT, content.readAllBytes());
    }

    // =========================================================
    // Key validation
    // =========================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "invoice.pdf",
            "my document.pdf",
            "facturación.pdf",
            "invoice-2026.pdf",
            "invoice_2026.pdf",
            "document",
            ".hidden",
            "document.tar.gz"
    })
    void shouldAcceptValidKey(String filename) {

        String key = createKey(filename);

        Assertions.assertDoesNotThrow(() -> DocumentValidator.validateKey(key));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            " ",
            "   ",
            "\t",
            "\n"
    })
    void shouldRejectMissingKey(String key) {

        InvalidDocumentException exception = Assertions.assertThrows(
                InvalidDocumentException.class,
                () -> DocumentValidator.validateKey(key)
        );

        Assertions.assertEquals("Key must not be null or empty", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "documents",
            "documents/" + VALID_UUID,
            "/documents/" + VALID_UUID + "/invoice.pdf",
            "documents/" + VALID_UUID + "/invoice.pdf/",
            "documents/" + VALID_UUID + "/folder/invoice.pdf",
            "documents/" + VALID_UUID + "//invoice.pdf",
            "documents/" + VALID_UUID + "/../invoice.pdf",
            "documents//" + VALID_UUID + "/invoice.pdf"
    })
    void shouldRejectKeyWithInvalidNumberOfParts(String key) {

        InvalidDocumentException exception = Assertions.assertThrows(
                InvalidDocumentException.class,
                () -> DocumentValidator.validateKey(key)
        );

        Assertions.assertEquals("Key must have 3 parts", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "files",
            "document",
            "Documents",
            "DOCUMENTS",
            "invalid",
            ""
    })
    void shouldRejectKeyWithInvalidPrefix(String prefix) {

        String key = prefix + "/" + VALID_UUID + "/" + VALID_FILENAME;

        InvalidDocumentException exception = Assertions.assertThrows(
                InvalidDocumentException.class,
                () -> DocumentValidator.validateKey(key)
        );

        Assertions.assertEquals("Key must start with documents", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            " ",
            "123",
            "invalid-uuid",
            "394acfd8-0a2e-4766-b8c0",
            "394acfd8-0a2e-4766-b8c0-7ea30f85fecZ",
            "394acfd80a2e4766b8c07ea30f85fec1"
    })
    void shouldRejectKeyWithInvalidUuid(String uuid) {

        String key = "documents/" + uuid + "/" + VALID_FILENAME;

        InvalidDocumentException exception = Assertions.assertThrows(
                InvalidDocumentException.class,
                () -> DocumentValidator.validateKey(key)
        );

        Assertions.assertEquals("Invalid UUID", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "1-1-1-1-1",
            "394ACFD8-0A2E-4766-B8C0-7EA30F85FEC1",
            "394acfd8-a2e-4766-b8c0-7ea30f85fec1"
    })
    void shouldRejectKeyWithNonCanonicalUuid(String uuid) {

        String key = "documents/" + uuid + "/" + VALID_FILENAME;

        InvalidDocumentException exception = Assertions.assertThrows(
                InvalidDocumentException.class,
                () -> DocumentValidator.validateKey(key)
        );

        Assertions.assertEquals("Invalid UUID format", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            " ",
            "   ",
            "\t",
            "\n"
    })
    void shouldRejectKeyWithMissingFilename(String filename) {

        String key = createKey(filename);

        InvalidDocumentException exception = Assertions.assertThrows(
                InvalidDocumentException.class,
                () -> DocumentValidator.validateKey(key)
        );

        Assertions.assertEquals("Filename must not be null or empty", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            ".",
            "..",
            "folder\\invoice.pdf",
            "..\\invoice.pdf",
            "invoice\n.pdf",
            "invoice\r.pdf",
            "invoice\t.pdf",
            "invoice\u0000.pdf",
            "invoice\u007F.pdf",
            "invoice\u0085.pdf"
    })
    void shouldRejectKeyWithInvalidFilename(String filename) {

        String key = createKey(filename);

        InvalidDocumentException exception = Assertions.assertThrows(
                InvalidDocumentException.class,
                () -> DocumentValidator.validateKey(key)
        );

        Assertions.assertEquals("Filename contains invalid characters", exception.getMessage());
    }

    // =========================================================
    // Helper methods
    // =========================================================

    private InputStream createContent() {
        return new ByteArrayInputStream(CONTENT);
    }

    private String createKey(String filename) {
        return "documents/" + VALID_UUID + "/" + filename;
    }
}