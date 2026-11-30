package com.rubenmarin.documentservice.application.port.in;

import com.rubenmarin.documentservice.application.model.DocumentContent;

import java.io.InputStream;

public interface DownloadDocumentUseCase {

    DocumentContent download(String key);
}
