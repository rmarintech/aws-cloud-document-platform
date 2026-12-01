package com.rubenmarin.documentservice.application.port.out;

import com.rubenmarin.documentservice.application.model.DocumentContent;
import com.rubenmarin.documentservice.application.model.DocumentMetadata;

import java.io.InputStream;

public interface DocumentStoragePort {

    /**
     * Recibe la clave única generada por nuestra aplicación
     */
    void upload(String key, String contentType, long contentLength, InputStream content);

    DocumentContent download(String key);

    DocumentMetadata getMetadata(String key);

    void delete(String key);
}
