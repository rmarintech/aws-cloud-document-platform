package com.rubenmarin.documentservice.infrastructure.adapter.out;

import com.rubenmarin.documentservice.application.exception.DocumentStorageException;
import com.rubenmarin.documentservice.application.port.out.DocumentPresigningPort;
import com.rubenmarin.documentservice.infrastructure.adapter.out.exception.S3ExceptionTranslator;
import com.rubenmarin.documentservice.infrastructure.adapter.out.exception.S3OperationExecutor;
import com.rubenmarin.documentservice.infrastructure.config.AwsProperties;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.util.function.Supplier;

public class S3PresigningAdapter implements DocumentPresigningPort {

    private final S3Presigner s3Presigner;
    private final AwsProperties awsProperties;

    public S3PresigningAdapter(S3Presigner s3Presigner, AwsProperties awsProperties) {
        this.s3Presigner = s3Presigner;
        this.awsProperties = awsProperties;
    }

    @Override
    public URI presignDownload(String key, Duration expiration) {

        String bucket = awsProperties.s3().bucket();

        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .build();

        GetObjectPresignRequest presignRequest =
                GetObjectPresignRequest.builder()
                        .signatureDuration(expiration)
                        .getObjectRequest(getObjectRequest)
                        .build();

        PresignedGetObjectRequest presignedRequest = S3OperationExecutor.executeS3Operation(
                "GetObjectPresign",
                key,
                () -> s3Presigner.presignGetObject(presignRequest)
        );

        try {
            return presignedRequest.url().toURI();
        } catch (URISyntaxException exception) {
            throw new DocumentStorageException("Failed to convert presigned URL to URI", exception);
        }
    }


}
