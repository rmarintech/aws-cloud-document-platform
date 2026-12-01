package com.rubenmarin.documentservice.application.validation;

import com.rubenmarin.documentservice.application.exception.InvalidDocumentException;

import java.io.InputStream;
import java.util.UUID;

public final class DocumentValidator {

    private DocumentValidator() {
    }

    public static void validateUpload(String filename, long contentLength, InputStream content) {

        validateFilename(filename);

        if (contentLength <= 0) {
            throw new InvalidDocumentException("Content length must be greater than 0");
        }
        if (content == null) {
            throw new InvalidDocumentException("Content must not be null");
        }
    }

    public static void validateKey(String key) {
        //documents/394acfd8-0a2e-4766-b8c0-7ea30f85fec1/invoice.pdf
        if (key == null || key.isBlank()) {
            throw new InvalidDocumentException("Key must not be null or empty");
        }

        String[] keyParts =  key.split("/", -1);

        if (keyParts.length != 3) {
            throw new InvalidDocumentException("Key must have 3 parts");
        }
        if (!keyParts[0].equals("documents")) {
            throw new InvalidDocumentException("Key must start with documents");
        }
        try {
            UUID uuid =  UUID.fromString(keyParts[1]);
            if (!uuid.toString().equals(keyParts[1])) {
                throw new InvalidDocumentException("Invalid UUID format");
            }
        } catch (IllegalArgumentException  exception) {
            throw new InvalidDocumentException("Invalid UUID");
        }

        validateFilename(keyParts[2]);

    }

    private static void validateFilename(String filename) {

        if (filename == null || filename.isBlank()) {
            throw new InvalidDocumentException("Filename must not be null or empty");
        }
        boolean containsControlCharacters = filename.codePoints().anyMatch(character -> Character.isISOControl(character));

        if (containsControlCharacters
                || filename.contains("/")
                || filename.contains("\\")
                || filename.equals(".")
                || filename.equals("..")) {
            throw new InvalidDocumentException("Filename contains invalid characters");
        }
    }
}