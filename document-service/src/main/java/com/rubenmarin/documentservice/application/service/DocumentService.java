package com.rubenmarin.documentservice.application.service;

import com.rubenmarin.documentservice.application.model.DocumentContent;
import com.rubenmarin.documentservice.application.model.DocumentMetadata;
import com.rubenmarin.documentservice.application.port.in.DeleteDocumentUseCase;
import com.rubenmarin.documentservice.application.port.in.DownloadDocumentUseCase;
import com.rubenmarin.documentservice.application.port.in.GetDocumentMetadataUseCase;
import com.rubenmarin.documentservice.application.port.in.UploadDocumentUseCase;
import com.rubenmarin.documentservice.application.port.out.DocumentStoragePort;
import com.rubenmarin.documentservice.application.validation.DocumentValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.util.UUID;

public class DocumentService implements UploadDocumentUseCase, DownloadDocumentUseCase, GetDocumentMetadataUseCase, DeleteDocumentUseCase {


    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);
    private final DocumentStoragePort documentStoragePort;

    public DocumentService(DocumentStoragePort documentStoragePort) {
        this.documentStoragePort = documentStoragePort;
    }


    @Override
    public String upload(String filename, String contentType, long contentLength, InputStream content) {

        DocumentValidator.validateUpload(filename, contentLength, content);

        String key = "documents/" + UUID.randomUUID() + "/" + filename;
        log.info("Uploading document: {}", key);

        documentStoragePort.upload(key, contentType, contentLength, content);
        return key;
    }


    @Override
    public DocumentContent download(String key) {
        DocumentValidator.validateKey(key);
        log.info("Downloading document: {}", key);
        return documentStoragePort.download(key);
    }

    @Override
    public DocumentMetadata getMetadata(String key) {
        DocumentValidator.validateKey(key);
        log.info("Retrieving document metadata: {}", key);
        return documentStoragePort.getMetadata(key);
    }

    @Override
    public void delete(String key) {
        DocumentValidator.validateKey(key);
        log.info("Deleting document: {}", key);
        documentStoragePort.delete(key);
    }
}
