package com.rubenmarin.documentservice.infrastructure.adapter.in.exception;

import com.rubenmarin.documentservice.application.exception.DocumentNotFoundException;
import com.rubenmarin.documentservice.application.exception.DocumentStorageException;
import com.rubenmarin.documentservice.application.exception.DocumentStorageUnavailableException;
import com.rubenmarin.documentservice.application.exception.InvalidDocumentException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * ¿Qué ventajas tiene ProblemDetail?
     * - No necesitamos crear nuestro propio DTO de errores.
     * - Proporciona una estructura estandarizada.
     * - Spring utiliza el código HTTP indicado en ProblemDetail.
     * - Permite añadir propiedades personalizadas posteriormente.
     * - Evitamos exponer detalles internos de AWS al cliente.
     */


    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(DocumentNotFoundException.class)
    public ProblemDetail handleDocumentNotFound(DocumentNotFoundException exception) {

        log.warn("{}", exception.getMessage());

        return createProblemDetail(
                HttpStatus.NOT_FOUND,
                "Document not found",
                exception.getMessage()
        );
    }

    @ExceptionHandler(InvalidDocumentException.class)
    public ProblemDetail handleInvalidDocument(InvalidDocumentException exception) {

        log.warn("{}", exception.getMessage());

        return createProblemDetail(
                HttpStatus.BAD_REQUEST,
                "Invalid document",
                exception.getMessage()
        );
    }

    @ExceptionHandler(DocumentStorageUnavailableException.class)
    public ProblemDetail handleStorageUnavailable(DocumentStorageUnavailableException exception) {

        log.error("Document storage unavailable", exception);

        return createProblemDetail(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Document storage unavailable",
                "Document storage is temporarily unavailable"
        );
    }

    @ExceptionHandler(DocumentStorageException.class)
    public ProblemDetail handleStorageException(DocumentStorageException exception) {

        log.error("Document storage operation failed", exception);

        return createProblemDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Document storage error",
                "An unexpected storage error occurred"
        );
    }

    private ProblemDetail createProblemDetail(HttpStatus status, String title, String detail) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(status, detail);
        problemDetail.setTitle(title);
        return problemDetail;
    }
}
