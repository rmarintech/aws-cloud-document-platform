package com.rubenmarin.documentservice.infrastructure.adapter.out;

import com.rubenmarin.documentservice.application.model.DocumentContent;
import com.rubenmarin.documentservice.application.model.DocumentMetadata;
import com.rubenmarin.documentservice.application.port.out.DocumentStoragePort;
import com.rubenmarin.documentservice.infrastructure.adapter.out.exception.S3ExceptionTranslator;
import com.rubenmarin.documentservice.infrastructure.config.AwsProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.io.InputStream;
import java.time.Instant;
import java.util.function.Supplier;

public class S3StorageAdapter implements DocumentStoragePort {

    private static final Logger log = LoggerFactory.getLogger(S3StorageAdapter.class);
    private final S3Client s3Client;
    private final AwsProperties awsProperties;

    public S3StorageAdapter(S3Client s3Client, AwsProperties awsProperties) {
        this.s3Client = s3Client;
        this.awsProperties = awsProperties;
    }

    @Override
    public void upload(String key, String contentType, long contentLength, InputStream content) {

        String bucket = awsProperties.s3().bucket();
        PutObjectRequest putObjectRequest = PutObjectRequest
                .builder()
                .bucket(bucket)
                .key(key)
                .contentType(contentType)
                .contentLength(contentLength)
                .build();

        RequestBody requestBody = RequestBody.fromInputStream(content, contentLength);

        PutObjectResponse putObjectResponse = executeS3Operation(
                "PutObject",
                key,
                () -> s3Client.putObject(putObjectRequest, requestBody)
        );

        String bucketKey = bucket + "/" + key;
        String versionId = putObjectResponse.versionId();
        String eTag = putObjectResponse.eTag();
        String serverSideEncryption = putObjectResponse.serverSideEncryptionAsString();
        int responseStatusCode = putObjectResponse.sdkHttpResponse().statusCode();

        log.info("Uploaded: bucketKey: {} , version: {} , eTag: {} , serverSideEncryption: {} , responseStatusCode: {}",
                bucketKey, versionId, eTag, serverSideEncryption, responseStatusCode);

    }

    @Override
    public DocumentContent download(String key) {

        String bucket = awsProperties.s3().bucket();

        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .build();

        ResponseInputStream<GetObjectResponse> responseInputStream = executeS3Operation(
                "GetObject",
                key,
                () -> s3Client.getObject(getObjectRequest)
        );


        GetObjectResponse response = responseInputStream.response();

        DocumentContent documentContent = new DocumentContent(
                responseInputStream,
                response.contentType(),
                response.contentLength()
        );

        log.info("Downloading {} / {} ", bucket, key);

        return documentContent;
    }

    @Override
    public DocumentMetadata getMetadata(String key) {

        String bucket = awsProperties.s3().bucket();

        HeadObjectRequest headObjectRequest = HeadObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .build();

        HeadObjectResponse headObjectResponse = executeS3Operation(
                "HeadObject",
                key,
                () -> s3Client.headObject(headObjectRequest)
        );

        String contentType = headObjectResponse.contentType();
        long contentLength = headObjectResponse.contentLength();
        Instant lastModified = headObjectResponse.lastModified();
        String eTag = headObjectResponse.eTag();

        DocumentMetadata documentMetadata = new DocumentMetadata(key, contentType, contentLength, lastModified, eTag);

        log.info("Retrieved document metadata: bucket={}, key={}", bucket, key);

        return documentMetadata;
    }

    @Override
    public void delete(String key) {

        String bucket = awsProperties.s3().bucket();

        DeleteObjectRequest deleteObjectRequest = DeleteObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .build();

        DeleteObjectResponse deleteObjectResponse = executeS3Operation(
                "DeleteObject",
                key,
                () -> s3Client.deleteObject(deleteObjectRequest)
        );

        log.info("Deleted document bucket={}, key={} ", bucket, key);
    }

    /**
     * Traducción de excepciones centralizada sin duplicar bloque try-catch.
     */
    private <T> T executeS3Operation(String operation, String key, Supplier<T> action) {
        try {
            return action.get();
        } catch (SdkException exception) {
            throw S3ExceptionTranslator.translate(operation, key, exception);
        }
    }
}
