package com.rubenmarin.documentservice.application.port.out;

import java.net.URI;
import java.time.Duration;

public interface DocumentPresigningPort {

    URI presignDownload(String key, Duration expiration);
}
