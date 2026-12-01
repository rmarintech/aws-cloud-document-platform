package com.rubenmarin.documentservice.infrastructure.adapter.in;

import com.rubenmarin.documentservice.application.model.DocumentContent;
import com.rubenmarin.documentservice.application.model.DocumentMetadata;
import com.rubenmarin.documentservice.application.port.in.DeleteDocumentUseCase;
import com.rubenmarin.documentservice.application.port.in.DownloadDocumentUseCase;
import com.rubenmarin.documentservice.application.port.in.GetDocumentMetadataUseCase;
import com.rubenmarin.documentservice.application.port.in.UploadDocumentUseCase;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

@ExtendWith(MockitoExtension.class)
class DocumentControllerTest {

    private static final String DOCUMENT_KEY = "documents/123/invoice.pdf";

    private static final byte[] DOCUMENT_BYTES = "Sample document content".getBytes(StandardCharsets.UTF_8);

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
                .build();
    }

    @Test
    void shouldDownloadDocumentSuccessfully() throws Exception {

        // Given
        prepareDocument("application/pdf");

        // When
        MvcResult result = performDownload();

        // Then
        mockMvc.perform(MockMvcRequestBuilders.asyncDispatch(result))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().bytes(DOCUMENT_BYTES));

        Mockito.verify(downloadDocumentUseCase).download(DOCUMENT_KEY);
    }

    @Test
    void shouldReturnCorrectContentType() throws Exception {

        // Given
        prepareDocument("application/pdf");

        // When
        MvcResult result = performDownload();

        // Then
        mockMvc.perform(MockMvcRequestBuilders.asyncDispatch(result))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().contentType(MediaType.APPLICATION_PDF));
    }

    @Test
    void shouldReturnCorrectContentLength() throws Exception {

        // Given
        prepareDocument("application/pdf");

        // When
        MvcResult result = performDownload();

        // Then
        mockMvc.perform(MockMvcRequestBuilders.asyncDispatch(result))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.header().longValue(
                        HttpHeaders.CONTENT_LENGTH,
                        DOCUMENT_BYTES.length
                ));
    }

    @Test
    void shouldUseOctetStreamWhenContentTypeIsNull() throws Exception {

        // Given
        prepareDocument(null);

        // When
        MvcResult result = performDownload();

        // Then
        mockMvc.perform(MockMvcRequestBuilders.asyncDispatch(result))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().contentType(MediaType.APPLICATION_OCTET_STREAM));
    }

    @Test
    void shouldUseOctetStreamWhenContentTypeIsBlank() throws Exception {

        // Given
        prepareDocument("   ");

        // When
        MvcResult result = performDownload();

        // Then
        mockMvc.perform(MockMvcRequestBuilders.asyncDispatch(result))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().contentType(MediaType.APPLICATION_OCTET_STREAM));
    }

    @Test
    void shouldUseOctetStreamWhenContentTypeIsInvalid() throws Exception {

        // Given
        prepareDocument("invalid-content-type");

        // When
        MvcResult result = performDownload();

        // Then
        mockMvc.perform(MockMvcRequestBuilders.asyncDispatch(result))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().contentType(MediaType.APPLICATION_OCTET_STREAM));
    }

    @Test
    void shouldCloseInputStreamAfterSuccessfulDownload() throws Exception {

        // Given
        InputStream inputStream = prepareDocument("application/pdf");

        // When
        MvcResult result = performDownload();

        mockMvc.perform(MockMvcRequestBuilders.asyncDispatch(result))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().bytes(DOCUMENT_BYTES));

        // Then
        Mockito.verify(inputStream, Mockito.times(1)).close();
    }

    @Test
    void shouldCloseInputStreamWhenStreamingFails() throws Exception {

        // Given
        InputStream inputStream = Mockito.mock(InputStream.class);

        IOException expectedException = new IOException("Error streaming document");

        Mockito.when(inputStream.transferTo(ArgumentMatchers.any(OutputStream.class)))
                .thenThrow(expectedException);

        DocumentContent documentContent = new DocumentContent(
                inputStream,
                "application/pdf",
                DOCUMENT_BYTES.length
        );

        Mockito.when(downloadDocumentUseCase.download(DOCUMENT_KEY))
                .thenReturn(documentContent);

        // When
        MvcResult result = performDownload();

        Object asyncResult = result.getAsyncResult(5000);

        // Then
        Assertions.assertInstanceOf(IOException.class, asyncResult);
        Assertions.assertSame(expectedException, asyncResult);

        Mockito.verify(inputStream, Mockito.times(1)).close();
    }

    private InputStream prepareDocument(String contentType) {

        InputStream inputStream = Mockito.spy(new ByteArrayInputStream(DOCUMENT_BYTES));

        DocumentContent documentContent = new DocumentContent(
                inputStream,
                contentType,
                DOCUMENT_BYTES.length
        );

        Mockito.when(downloadDocumentUseCase.download(DOCUMENT_KEY))
                .thenReturn(documentContent);

        return inputStream;
    }

    private MvcResult performDownload() throws Exception {

        return mockMvc.perform(
                        MockMvcRequestBuilders.get("/api/v1/documents")
                                .param("key", DOCUMENT_KEY)
                )
                .andExpect(MockMvcResultMatchers.request().asyncStarted())
                .andReturn();
    }

    @Test
    void shouldReturnCorrectContentDisposition() throws Exception {

        // Given
        prepareDocument("application/pdf");

        // When
        MvcResult result = performDownload();

        // Then
        mockMvc.perform(MockMvcRequestBuilders.asyncDispatch(result))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.header().exists(HttpHeaders.CONTENT_DISPOSITION))
                .andExpect(mvcResult -> {

                    String headerValue = mvcResult.getResponse()
                            .getHeader(HttpHeaders.CONTENT_DISPOSITION);

                    ContentDisposition contentDisposition = ContentDisposition.parse(headerValue);

                    Assertions.assertEquals("attachment", contentDisposition.getType());
                    Assertions.assertEquals("invoice.pdf", contentDisposition.getFilename());
                });
    }

    @Test
    void shouldRetrieveDocumentMetadataSuccessfully() throws Exception {

        // Given
        DocumentMetadata documentMetadata = new DocumentMetadata(
                DOCUMENT_KEY,
                "application/pdf",
                1024L,
                Instant.parse("2026-11-30T10:00:00Z"),
                "test-etag"
        );

        Mockito.when(getDocumentMetadataUseCase.getMetadata(DOCUMENT_KEY))
                .thenReturn(documentMetadata);

        // When & Then
        mockMvc.perform(
                        MockMvcRequestBuilders.get("/api/v1/documents/metadata")
                                .param("key", DOCUMENT_KEY)
                )
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.jsonPath("$.key").value(DOCUMENT_KEY))
                .andExpect(MockMvcResultMatchers.jsonPath("$.contentType").value("application/pdf"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.contentLength").value(1024))
                .andExpect(MockMvcResultMatchers.jsonPath("$.lastModified").exists())
                .andExpect(MockMvcResultMatchers.jsonPath("$.eTag").value("test-etag"));

        Mockito.verify(getDocumentMetadataUseCase, Mockito.times(1))
                .getMetadata(DOCUMENT_KEY);
    }

    @Test
    void shouldReturnBadRequestWhenMetadataKeyIsMissing() throws Exception {

        // When & Then
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/documents/metadata"))
                .andExpect(MockMvcResultMatchers.status().isBadRequest());

        Mockito.verifyNoInteractions(getDocumentMetadataUseCase);
    }

    @Test
    void shouldDeleteDocumentSuccessfully() throws Exception {

        // When & Then
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/documents").param("key", DOCUMENT_KEY))
                .andExpect(MockMvcResultMatchers.status().isNoContent())
                .andExpect(MockMvcResultMatchers.content().string(""));

        Mockito.verify(deleteDocumentUseCase, Mockito.times(1))
                .delete(DOCUMENT_KEY);
    }

    @Test
    void shouldReturnBadRequestWhenDeleteKeyIsMissing() throws Exception {

        // When & Then
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/documents"))
                .andExpect(MockMvcResultMatchers.status().isBadRequest());

        Mockito.verifyNoInteractions(deleteDocumentUseCase);
    }
}