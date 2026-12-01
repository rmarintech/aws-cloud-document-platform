package com.rubenmarin.documentservice.infrastructure.adapter.in;

import com.rubenmarin.documentservice.application.model.DocumentContent;
import com.rubenmarin.documentservice.application.model.DocumentMetadata;
import com.rubenmarin.documentservice.application.port.in.DeleteDocumentUseCase;
import com.rubenmarin.documentservice.application.port.in.DownloadDocumentUseCase;
import com.rubenmarin.documentservice.application.port.in.GetDocumentMetadataUseCase;
import com.rubenmarin.documentservice.application.port.in.UploadDocumentUseCase;
import com.rubenmarin.documentservice.infrastructure.adapter.in.interceptor.DocumentStreamingInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.request.async.WebAsyncManager;
import org.springframework.web.context.request.async.WebAsyncUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {

    private static final Logger log = LoggerFactory.getLogger(DocumentController.class);
    private final UploadDocumentUseCase uploadDocumentUseCase;
    private final DownloadDocumentUseCase downloadDocumentUseCase;
    private final GetDocumentMetadataUseCase getDocumentMetadataUseCase;
    private final DeleteDocumentUseCase deleteDocumentUseCase;

    public DocumentController(
            UploadDocumentUseCase uploadDocumentUseCase,
            DownloadDocumentUseCase downloadDocumentUseCase,
            GetDocumentMetadataUseCase getDocumentMetadataUseCase,
            DeleteDocumentUseCase deleteDocumentUseCase) {
        this.uploadDocumentUseCase = uploadDocumentUseCase;
        this.downloadDocumentUseCase = downloadDocumentUseCase;
        this.getDocumentMetadataUseCase = getDocumentMetadataUseCase;
        this.deleteDocumentUseCase = deleteDocumentUseCase;
    }

    @DeleteMapping
    public ResponseEntity<Void> deleteDocument(@RequestParam("key") String key) {
        deleteDocumentUseCase.delete(key);

        return ResponseEntity.noContent().build();

    }

    @GetMapping("/metadata")
    public ResponseEntity<DocumentMetadata> getMetadataDocument(@RequestParam("key") String key) {
        DocumentMetadata documentMetadata = getDocumentMetadataUseCase.getMetadata(key);

        return ResponseEntity.ok()
                .body(documentMetadata);

    }


    @GetMapping
    public ResponseEntity<StreamingResponseBody> downloadDocument(@RequestParam("key") String key, HttpServletRequest request) {

        DocumentContent documentContent = downloadDocumentUseCase.download(key);
        try {

            /**
             * WebAsyncUtils.getAsyncManager() recupera el gestor asíncrono asociado a la petición actual.
             * registerCallableInterceptor() registra nuestro interceptor mediante una clave identificativa.
             */

            WebAsyncManager asyncManager = WebAsyncUtils.getAsyncManager(request);

            // Este interceptor será una segunda protección para cerrar DocumentContent
            // cuando finalice la petición asíncrona,
            // incluso si nuestro StreamingResponseBody no ha llegado a ejecutarse.
            asyncManager.registerCallableInterceptor(
                    "documentStreamingInterceptor",
                    new DocumentStreamingInterceptor(documentContent)
            );

            ContentDisposition contentDisposition = ContentDisposition
                    .attachment()
                    .filename(extractFilename(key), StandardCharsets.UTF_8)
                    .build();

            StreamingResponseBody responseBody = outputStream -> {

                try (DocumentContent document = documentContent) {
                    document.getContent().transferTo(outputStream);
                }
            };

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition.toString())
                    .contentType(resolveMediaType(documentContent.getContentType()))
                    .contentLength(documentContent.getContentLength())
                    .body(responseBody);

        } catch (RuntimeException exception) {
            /*
             *   ¿Por qué catch y no finally?
             *       - finally: cerraría siempre el documento, incluso cuando funciona correctamente.
             *       - catch: solamente lo cierra si se produce una excepción durante la preparación de la respuesta.
             *       - try-with-resources interior: lo cierra cuando termina la transmisión.
             */
            try {
                documentContent.close();
            } catch (IOException closeException) {
                /*
                 *   ¿Qué hace addSuppressed()?
                 *   Si se produce una excepción al preparar la respuesta y,
                 *   posteriormente, otra al cerrar el documento,
                 *   conservamos ambas excepciones sin perder la causa original.
                 */
                exception.addSuppressed(closeException);
            }

            throw exception;

        }

    }

    @PostMapping
    public ResponseEntity<String> uploadDocument(@RequestParam("file") MultipartFile file) {

        String filename = file.getOriginalFilename();
        String contentType = file.getContentType();
        long contentLength = file.getSize();

        try (InputStream content = file.getInputStream()) {

            String response = uploadDocumentUseCase.upload(filename, contentType, contentLength, content);

            return new ResponseEntity<>(response, HttpStatus.CREATED);

        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error reading document", e);
        }
    }

    private MediaType resolveMediaType(String contentType) {

        if (contentType == null || contentType.isBlank()) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }

        try {
            return MediaType.parseMediaType(contentType);

        } catch (InvalidMediaTypeException e) {
            log.warn("Invalid content type: {}", contentType);
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    private String extractFilename(String key) {
        //documents/394acfd8-0a2e-4766-b8c0-7ea30f85fec1/Invoice.pdf
        return key.substring(key.lastIndexOf('/') + 1);
    }
}
