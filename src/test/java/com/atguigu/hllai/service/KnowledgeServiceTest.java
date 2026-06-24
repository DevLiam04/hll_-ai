package com.atguigu.hllai.service;

import com.atguigu.hllai.DTO.KnowledgeFileInfo;
import com.atguigu.hllai.repository.FileRepository;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.mock.web.MockMultipartFile;
import reactor.core.publisher.Flux;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class KnowledgeServiceTest {

    private final FileRepository fileRepository = mock(FileRepository.class);
    private final VectorStore vectorStore = mock(VectorStore.class);
    private final ChatClient chatClient = mock(ChatClient.class);
    private final ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
    private final ChatClient.StreamResponseSpec streamResponseSpec = mock(ChatClient.StreamResponseSpec.class);

    @Test
    void chatSearchesOnlyCurrentChatDocumentsAndStreamsAnswer() {
        KnowledgeService service = new KnowledgeService(fileRepository, vectorStore, chatClient, resource -> List.of());
        Document document = new Document("PDF context", Map.of("chatId", "chat-1", "fileId", "file-1"));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(document));
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(anyConsumer())).thenReturn(requestSpec);
        when(requestSpec.stream()).thenReturn(streamResponseSpec);
        when(streamResponseSpec.content()).thenReturn(Flux.just("ok"));

        service.chat("chat-1", "question").blockFirst();

        verify(vectorStore).similaritySearch(any(SearchRequest.class));
        verify(requestSpec).user(org.mockito.ArgumentMatchers.contains("PDF context"));
        verify(requestSpec).user(org.mockito.ArgumentMatchers.contains("PDF资料"));
        verify(requestSpec).advisors(anyConsumer());
    }

    @Test
    void importPdfSavesFileBeforeVectorImport() throws Exception {
        KnowledgeService service = new KnowledgeService(
                fileRepository,
                vectorStore,
                chatClient,
                resource -> List.of(new Document("PDF context", Map.of("chatId", "chat-1", "fileId", "file-1")))
        );
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "demo.pdf",
                "application/pdf",
                "%PDF-1.4".getBytes(StandardCharsets.UTF_8)
        );
        KnowledgeFileInfo saved = new KnowledgeFileInfo("file-1", "chat-1", "demo.pdf", "D:/tmp/demo.pdf", 8L, "READY");
        when(fileRepository.save("chat-1", file)).thenReturn(saved);

        service.importPdf("chat-1", file);

        verify(fileRepository).save("chat-1", file);
        verify(vectorStore).add(any(List.class));
    }

    @Test
    void chatScopesKnowledgeSearchByVisitorAndChatId() {
        KnowledgeService service = new KnowledgeService(fileRepository, vectorStore, chatClient, resource -> List.of());
        Document document = new Document("Scoped PDF context", Map.of("chatId", "visitor-a__chat-1", "fileId", "file-1"));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(document));
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(anyConsumer())).thenReturn(requestSpec);
        when(requestSpec.stream()).thenReturn(streamResponseSpec);
        when(streamResponseSpec.content()).thenReturn(Flux.just("ok"));

        service.chat("visitor-a", "chat-1", "question").blockFirst();

        verify(requestSpec).user(org.mockito.ArgumentMatchers.contains("Scoped PDF context"));
        verify(requestSpec).advisors(anyConsumer());
    }

    @Test
    void chatDoesNotScopeAlreadyScopedFrontendChatIdTwice() {
        KnowledgeService service = new KnowledgeService(fileRepository, vectorStore, chatClient, resource -> List.of());
        Document document = new Document("Frontend returned scoped PDF context", Map.of("chatId", "visitor-a__chat-1", "fileId", "file-1"));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenAnswer(invocation -> {
            SearchRequest request = invocation.getArgument(0);
            Filter.Expression expression = request.getFilterExpression();
            Filter.Key key = assertInstanceOf(Filter.Key.class, expression.left());
            Filter.Value value = assertInstanceOf(Filter.Value.class, expression.right());
            assertEquals("chatId", key.key());
            assertEquals("visitor-a__chat-1", String.valueOf(value.value()));
            return List.of(document);
        });
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(anyConsumer())).thenReturn(requestSpec);
        when(requestSpec.stream()).thenReturn(streamResponseSpec);
        when(streamResponseSpec.content()).thenReturn(Flux.just("ok"));

        service.chat("visitor-a", "visitor-a__chat-1", "question").blockFirst();

        verify(requestSpec).user(org.mockito.ArgumentMatchers.contains("Frontend returned scoped PDF context"));
        verify(fileRepository, org.mockito.Mockito.never()).getFile("visitor-a__visitor-a__chat-1");
    }

    @Test
    void chatFallsBackToPdfTextWhenVectorSearchFails() {
        KnowledgeService service = new KnowledgeService(
                fileRepository,
                vectorStore,
                chatClient,
                resource -> List.of(new Document("Hospital System includes Patient Data and Visit Data.", Map.of()))
        );
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenThrow(new RuntimeException("embedding failed"));
        when(fileRepository.getFile("visitor-a__chat-1")).thenReturn(mock(org.springframework.core.io.Resource.class));
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(anyConsumer())).thenReturn(requestSpec);
        when(requestSpec.stream()).thenReturn(streamResponseSpec);
        when(streamResponseSpec.content()).thenReturn(Flux.just("ok"));

        service.chat("visitor-a", "chat-1", "What does the hospital system include?").blockFirst();

        verify(requestSpec).user(org.mockito.ArgumentMatchers.contains("Hospital System includes Patient Data and Visit Data."));
    }

    @Test
    void chatFallsBackToPdfTextWhenVectorSearchIsEmpty() {
        KnowledgeService service = new KnowledgeService(
                fileRepository,
                vectorStore,
                chatClient,
                resource -> List.of(new Document("Course Registration System includes Student Data.", Map.of()))
        );
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());
        when(fileRepository.getFile("visitor-a__chat-1")).thenReturn(mock(org.springframework.core.io.Resource.class));
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(anyConsumer())).thenReturn(requestSpec);
        when(requestSpec.stream()).thenReturn(streamResponseSpec);
        when(streamResponseSpec.content()).thenReturn(Flux.just("ok"));

        service.chat("visitor-a", "chat-1", "What data is in course registration?").blockFirst();

        verify(requestSpec).user(org.mockito.ArgumentMatchers.contains("Course Registration System includes Student Data."));
    }

    @Test
    void chatReturnsPdfExcerptWhenChatModelFails() {
        KnowledgeService service = new KnowledgeService(fileRepository, vectorStore, chatClient, resource -> List.of());
        Document document = new Document("""
                Hospital System: Patient visits hospital and receives treatment
                Patient Data: Patient ID, name, gender, age, phone number, address
                Visit Data: Visit ID, registration number, visit date, department
                """, Map.of("chatId", "visitor-a__chat-1", "fileId", "file-1"));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(document));
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(anyConsumer())).thenReturn(requestSpec);
        when(requestSpec.stream()).thenReturn(streamResponseSpec);
        when(streamResponseSpec.content()).thenReturn(Flux.error(new RuntimeException("api key failed")));

        String answer = service.chat("visitor-a", "chat-1", "Hospital system includes which data?")
                .collectList()
                .block()
                .stream()
                .reduce("", String::concat);

        org.junit.jupiter.api.Assertions.assertTrue(answer.contains("Patient Data"));
        org.junit.jupiter.api.Assertions.assertTrue(answer.contains("Visit Data"));
    }

    @Test
    void localAnswerPrioritizesPromptRelevantPdfLines() {
        KnowledgeService service = new KnowledgeService(fileRepository, vectorStore, chatClient, resource -> List.of());
        Document document = new Document("""
                Lab 01: Data Identification and Grouping
                Objective: Identify possible raw data items in six real business systems.
                Category Possible Data Items
                Hospital System: Patient visits hospital and receives treatment
                Category Possible Data Items
                Patient Data: Patient ID, name, gender, age, phone number, address
                Visit Data: Visit ID, registration number, visit date, department
                Billing Data: consultation fee, medicine fee, total charge
                """, Map.of("chatId", "visitor-a__chat-1", "fileId", "file-1"));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(document));
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(anyConsumer())).thenReturn(requestSpec);
        when(requestSpec.stream()).thenReturn(streamResponseSpec);
        when(streamResponseSpec.content()).thenReturn(Flux.error(new RuntimeException("api key failed")));

        String answer = service.chat("visitor-a", "chat-1", "Hospital system includes which data?")
                .collectList()
                .block()
                .stream()
                .reduce("", String::concat);

        org.junit.jupiter.api.Assertions.assertTrue(answer.contains("Hospital System"));
        if (answer.contains("Lab 01")) {
            org.junit.jupiter.api.Assertions.assertTrue(answer.indexOf("Hospital System") < answer.indexOf("Lab 01"));
        }
        org.junit.jupiter.api.Assertions.assertTrue(answer.contains("Patient Data"));
        org.junit.jupiter.api.Assertions.assertTrue(answer.contains("Visit Data"));
    }

    @Test
    void importPdfScopesStoredChatIdByVisitor() throws Exception {
        KnowledgeService service = new KnowledgeService(
                fileRepository,
                vectorStore,
                chatClient,
                resource -> List.of(new Document("PDF context", Map.of()))
        );
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "demo.pdf",
                "application/pdf",
                "%PDF-1.4".getBytes(StandardCharsets.UTF_8)
        );
        KnowledgeFileInfo saved = new KnowledgeFileInfo("file-1", "visitor-a__chat-1", "demo.pdf", "D:/tmp/demo.pdf", 8L, "READY");
        when(fileRepository.save("visitor-a__chat-1", file)).thenReturn(saved);

        service.importPdf("visitor-a", "chat-1", file);

        verify(fileRepository).save("visitor-a__chat-1", file);
        verify(vectorStore).add(any(List.class));
    }

    @Test
    void importPdfDoesNotScopeAlreadyScopedFrontendChatIdTwice() throws Exception {
        KnowledgeService service = new KnowledgeService(
                fileRepository,
                vectorStore,
                chatClient,
                resource -> List.of(new Document("PDF context", Map.of()))
        );
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "demo.pdf",
                "application/pdf",
                "%PDF-1.4".getBytes(StandardCharsets.UTF_8)
        );
        KnowledgeFileInfo saved = new KnowledgeFileInfo("file-1", "visitor-a__chat-1", "demo.pdf", "D:/tmp/demo.pdf", 8L, "READY");
        when(fileRepository.save("visitor-a__chat-1", file)).thenReturn(saved);

        service.importPdf("visitor-a", "visitor-a__chat-1", file);

        verify(fileRepository).save("visitor-a__chat-1", file);
        verify(fileRepository, org.mockito.Mockito.never()).save("visitor-a__visitor-a__chat-1", file);
        verify(vectorStore).add(any(List.class));
    }

    @Test
    void importPdfReturnsIndexFailedWhenVectorImportFails() throws Exception {
        KnowledgeService service = new KnowledgeService(
                fileRepository,
                vectorStore,
                chatClient,
                resource -> List.of(new Document("PDF context", Map.of()))
        );
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "demo.pdf",
                "application/pdf",
                "%PDF-1.4".getBytes(StandardCharsets.UTF_8)
        );
        KnowledgeFileInfo saved = new KnowledgeFileInfo("file-1", "visitor-a__chat-1", "demo.pdf", "D:/tmp/demo.pdf", 8L, "READY");
        when(fileRepository.save("visitor-a__chat-1", file)).thenReturn(saved);
        doThrow(new RuntimeException("embedding failed")).when(vectorStore).add(any(List.class));

        KnowledgeFileInfo result = service.importPdf("visitor-a", "chat-1", file);

        assertEquals("INDEX_FAILED", result.status());
        verify(fileRepository).save("visitor-a__chat-1", file);
    }

    @SuppressWarnings("unchecked")
    private static Consumer<ChatClient.AdvisorSpec> anyConsumer() {
        return any(Consumer.class);
    }
}
