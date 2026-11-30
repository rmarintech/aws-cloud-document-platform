package com.rubenmarin.documentservice.application.port.in;

import com.rubenmarin.documentservice.application.model.DocumentMetadata;

public interface GetDocumentMetadataUseCase {

    DocumentMetadata getMetadata(String key);
}
