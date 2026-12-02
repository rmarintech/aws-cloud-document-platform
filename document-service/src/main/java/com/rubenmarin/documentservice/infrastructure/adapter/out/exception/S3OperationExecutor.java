package com.rubenmarin.documentservice.infrastructure.adapter.out.exception;

import software.amazon.awssdk.core.exception.SdkException;

import java.util.function.Supplier;

public final class S3OperationExecutor {

    private S3OperationExecutor() {
    }
    /**
     * Traducción de excepciones centralizada sin duplicar bloque try-catch.
     */
    public static <T> T executeS3Operation(String operation, String key, Supplier<T> action) {
        try {
            return action.get();
        } catch (SdkException exception) {
            throw S3ExceptionTranslator.translate(operation, key, exception);
        }
    }
}
