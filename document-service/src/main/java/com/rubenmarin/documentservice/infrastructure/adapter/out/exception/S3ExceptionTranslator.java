package com.rubenmarin.documentservice.infrastructure.adapter.out.exception;

import com.rubenmarin.documentservice.application.exception.DocumentNotFoundException;
import com.rubenmarin.documentservice.application.exception.DocumentStorageException;
import com.rubenmarin.documentservice.application.exception.DocumentStorageUnavailableException;
import software.amazon.awssdk.core.exception.ApiCallAttemptTimeoutException;
import software.amazon.awssdk.core.exception.ApiCallTimeoutException;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.model.AccessDeniedException;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

public final class S3ExceptionTranslator {
    /**
     *
     * AwsServiceException -> AWS ha recibido la petición y ha respondido con un error.
     * SdkClientException  -> Se ha producido un problema en el cliente Java, ej: conexión, credenciales o procesamiento de la respuesta.
     * <p>
     * NoSuchKeyException                                               ->	DocumentNotFoundException
     * 404 al consultar o descargar un objeto de un bucket existente	->  DocumentNotFoundException
     * 429, 500, 502, 503, 504	                                        ->  DocumentStorageUnavailableException
     * 403 Forbidden	                                                ->  DocumentStorageException
     * Otros errores	                                                ->  DocumentStorageException
     * <p>
     * Importante:
     * - No todos los errores 404 significan que el documento no exista. También podría no existir el bucket.
     * - No todos los errores de cliente son problemas temporales de disponibilidad.
     */

    private S3ExceptionTranslator() {
    }

    public static RuntimeException translate(
            String operation,
            String key,
            SdkException exception) {

        String message = "S3 operation failed: " + operation + ", key: " + key;

        if (exception instanceof NoSuchKeyException) {
            return new DocumentNotFoundException(key, exception);
        }

        if (exception instanceof NoSuchBucketException) {
            return new DocumentStorageException(message, exception);
        }

        if (exception instanceof AccessDeniedException) {
            return new DocumentStorageException(message, exception);
        }

        if (exception instanceof S3Exception s3Exception) {
            int statusCode = s3Exception.statusCode();

            if (statusCode == 404 && ("HeadObject".equals(operation) || "GetObject".equals(operation))) {
                return new DocumentNotFoundException(key, exception);
            }

            if (statusCode == 429 || statusCode == 500 || statusCode == 502 || statusCode == 503 || statusCode == 504) {
                return new DocumentStorageUnavailableException(message, exception);
            }
        }
        if (exception instanceof SdkClientException clientException) {
            // No debemos traducir automáticamente todas las instancias de SdkClientException a DocumentStorageUnavailableException,
            // porque pueden representar problemas de conectividad, configuración, credenciales o procesamiento de respuestas.
            if (isConnectivityFailure(clientException)) {
                return new DocumentStorageUnavailableException(message, exception);
            }
        }

        return new DocumentStorageException(message, exception);
    }

    private static boolean isConnectivityFailure(SdkClientException exception) {
        // ApiCallTimeoutException	      --> Se ha superado el tiempo máximo de la operación completa.
        // ApiCallAttemptTimeoutException --> Se ha superado el tiempo máximo de un intento individual.
        // SdkClientException	          --> Error genérico del cliente Java.
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof ApiCallTimeoutException ||
                    cause instanceof ApiCallAttemptTimeoutException ||
                    cause instanceof ConnectException ||
                    cause instanceof SocketTimeoutException ||
                    cause instanceof UnknownHostException) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }
}
