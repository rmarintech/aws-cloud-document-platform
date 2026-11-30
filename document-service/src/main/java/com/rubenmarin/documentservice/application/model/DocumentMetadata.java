package com.rubenmarin.documentservice.application.model;

import java.time.Instant;

public record DocumentMetadata(
        String key,
        String contentType,
        long contentLength,
        Instant lastModified,
        String eTag

) {
}
