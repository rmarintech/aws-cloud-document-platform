package com.rubenmarin.documentservice.infrastructure.adapter.in.exception;

import com.rubenmarin.documentservice.application.exception.DocumentNotFoundException;
import com.rubenmarin.documentservice.application.exception.DocumentStorageException;
import com.rubenmarin.documentservice.application.exception.DocumentStorageUnavailableException;
import com.rubenmarin.documentservice.application.exception.InvalidDocumentException;
import com.rubenmarin.documentservice.application.port.in.DeleteDocumentUseCase;
import com.rubenmarin.documentservice.application.port.in.DownloadDocumentUseCase;
import com.rubenmarin.documentservice.application.port.in.GetDocumentMetadataUseCase;
import com.rubenmarin.documentservice.application.port.in.UploadDocumentUseCase;
import com.rubenmarin.documentservice.infrastructure.adapter.in.DocumentController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class GlobalExceptionHandlerTest {

    private static final String DOCUMENT_KEY = "documents/123/invoice.pdf";

    private static final String BASE_URL = "/api/v1/documents";

    @Mock
    private UploadDocumentUseCase uploadDocumentUseCase;

    @Mock
    private DownloadDocumentUseCase downloadDocumentUseCase;

    @Mock
    private GetDocumentMetadataUseCase getDocumentMetadataUseCase;

    @Mock
    private DeleteDocumentUseCase deleteDocumentUseCase;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {

        DocumentController documentController = new DocumentController(
                uploadDocumentUseCase,
                downloadDocumentUseCase,
                getDocumentMetadataUseCase,
                deleteDocumentUseCase
        );

        mockMvc = MockMvcBuilders
                .standaloneSetup(documentController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void shouldReturnNotFoundWhenDocumentDoesNotExist() throws Exception {

        // Given
        DocumentNotFoundException exception =
                new DocumentNotFoundException(
                        DOCUMENT_KEY,
                        new RuntimeException("S3 object not found")
                );

        Mockito.when(downloadDocumentUseCase.download(DOCUMENT_KEY))
                .thenThrow(exception);

        // When & Then
        mockMvc.perform(MockMvcRequestBuilders.get(BASE_URL).param("key", DOCUMENT_KEY))
                .andExpect(MockMvcResultMatchers.status().isNotFound())
                .andExpect(MockMvcResultMatchers.content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(MockMvcResultMatchers.jsonPath("$.status").value(404))
                .andExpect(MockMvcResultMatchers.jsonPath("$.title").value("Document not found"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.detail").value("Document not found: " + DOCUMENT_KEY));

        Mockito.verify(downloadDocumentUseCase).download(DOCUMENT_KEY);
    }

    @Test
    void shouldReturnBadRequestWhenDocumentIsInvalid() throws Exception {

        // Given
        String invalidKey = "invalid-key";

        InvalidDocumentException exception = new InvalidDocumentException("Invalid document key");

        Mockito.when(downloadDocumentUseCase.download(invalidKey)).thenThrow(exception);

        // When & Then
        mockMvc.perform(MockMvcRequestBuilders.get(BASE_URL).param("key", invalidKey))
                .andExpect(MockMvcResultMatchers.status().isBadRequest())
                .andExpect(MockMvcResultMatchers.content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(MockMvcResultMatchers.jsonPath("$.status").value(400))
                .andExpect(MockMvcResultMatchers.jsonPath("$.title").value("Invalid document"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.detail").value("Invalid document key"));

        Mockito.verify(downloadDocumentUseCase).download(invalidKey);
    }

    @Test
    void shouldReturnServiceUnavailableWhenStorageIsUnavailable() throws Exception {

        // Given
        DocumentStorageUnavailableException exception =
                new DocumentStorageUnavailableException(
                        "S3 connection failed",
                        new RuntimeException("Connection refused")
                );

        Mockito.when(downloadDocumentUseCase.download(DOCUMENT_KEY)).thenThrow(exception);

        // When & Then
        mockMvc.perform(MockMvcRequestBuilders.get(BASE_URL).param("key", DOCUMENT_KEY))
                .andExpect(MockMvcResultMatchers.status().isServiceUnavailable())
                .andExpect(MockMvcResultMatchers.content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(MockMvcResultMatchers.jsonPath("$.status").value(503))
                .andExpect(MockMvcResultMatchers.jsonPath("$.title").value("Document storage unavailable"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.detail").value("Document storage is temporarily unavailable"));

        Mockito.verify(downloadDocumentUseCase).download(DOCUMENT_KEY);
    }

    @Test
    void shouldReturnInternalServerErrorWhenStorageFails() throws Exception {

        // Given
        DocumentStorageException exception =
                new DocumentStorageException(
                        "S3 access denied",
                        new RuntimeException("AWS credentials error")
                );

        Mockito.when(downloadDocumentUseCase.download(DOCUMENT_KEY)).thenThrow(exception);

        // When & Then
        mockMvc.perform(MockMvcRequestBuilders.get(BASE_URL).param("key", DOCUMENT_KEY))
                .andExpect(MockMvcResultMatchers.status().isInternalServerError())
                .andExpect(MockMvcResultMatchers.content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(MockMvcResultMatchers.jsonPath("$.status").value(500))
                .andExpect(MockMvcResultMatchers.jsonPath("$.title").value("Document storage error"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.detail").value("An unexpected storage error occurred"));

        Mockito.verify(downloadDocumentUseCase).download(DOCUMENT_KEY);
    }
}