package com.atguigu.hllai.service;

import com.atguigu.hllai.DTO.KnowledgeFileInfo;
import com.atguigu.hllai.constants.ErrorCode;
import com.atguigu.hllai.exception.BusinessException;
import com.atguigu.hllai.repository.FileRepository;
import com.atguigu.hllai.repository.RedisChatMemoryReposity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.ExtractedTextFormatter;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.reader.pdf.config.PdfDocumentReaderConfig;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

@Service
public class KnowledgeService {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeService.class);

    private final FileRepository fileRepository;
    private final VectorStore vectorStore;
    private final KnowledgeVectorSearchService vectorSearchService;
    private final ChatClient chatClient;
    private final Function<Resource, List<Document>> pdfReader;

    @Autowired
    public KnowledgeService(FileRepository fileRepository,
                            VectorStore vectorStore,
                            KnowledgeVectorSearchService vectorSearchService,
                            @Qualifier("knowledgeChatClient") ChatClient chatClient) {
        this(fileRepository, vectorStore, vectorSearchService, chatClient, KnowledgeService::readPdf);
    }

    KnowledgeService(FileRepository fileRepository,
                     VectorStore vectorStore,
                     ChatClient chatClient,
                     Function<Resource, List<Document>> pdfReader) {
        this(fileRepository, vectorStore, new KnowledgeVectorSearchService(vectorStore), chatClient, pdfReader);
    }

    KnowledgeService(FileRepository fileRepository,
                     VectorStore vectorStore,
                     KnowledgeVectorSearchService vectorSearchService,
                     ChatClient chatClient,
                     Function<Resource, List<Document>> pdfReader) {
        this.fileRepository = fileRepository;
        this.vectorStore = vectorStore;
        this.vectorSearchService = vectorSearchService;
        this.chatClient = chatClient;
        this.pdfReader = pdfReader;
    }

    public KnowledgeFileInfo importPdf(String chatId, MultipartFile file) {
        KnowledgeFileInfo fileInfo = fileRepository.save(chatId, file);
        Resource resource = fileRepository.getFile(chatId);
        List<Document> documents = pdfReader.apply(resource).stream()
                .map(document -> withKnowledgeMetadata(document, fileInfo))
                .toList();
        if (!documents.isEmpty()) {
            try {
                vectorStore.add(documents);
            } catch (RuntimeException ex) {
                log.warn("向量存储索引失败，文件已保存但索引未建立。chatId={}, fileId={}", chatId, fileInfo.fileId(), ex);
                return fileInfo.withStatus("INDEX_FAILED");
            }
        }
        return fileInfo;
    }

    public KnowledgeFileInfo deletePdf(String chatId, String fileId) {
        KnowledgeFileInfo fileInfo = fileRepository.deleteFile(chatId, fileId);
        if (fileInfo != null) {
            try {
                vectorStore.delete("fileId == '" + fileId + "'");
            } catch (RuntimeException ex) {
                log.warn("删除向量索引失败。chatId={}, fileId={}", chatId, fileId, ex);
            }
        }
        return fileInfo;
    }

    public KnowledgeFileInfo deletePdf(String visitorId, String chatId, String fileId) {
        return deletePdf(normalizeScopedChatId(visitorId, chatId), fileId);
    }

    public KnowledgeFileInfo importPdf(String visitorId, String chatId, MultipartFile file) {
        return importPdf(normalizeScopedChatId(visitorId, chatId), file);
    }

    public List<KnowledgeFileInfo> listFiles(String chatId) {
        return fileRepository.listFiles(chatId);
    }

    public List<KnowledgeFileInfo> listFiles(String visitorId, String chatId) {
        return listFiles(normalizeScopedChatId(visitorId, chatId));
    }

    public Resource download(String chatId) {
        return fileRepository.getFile(chatId);
    }

    public Resource download(String visitorId, String chatId) {
        return download(normalizeScopedChatId(visitorId, chatId));
    }

    public Resource download(String visitorId, String chatId, String fileId) {
        String scopedChatId = normalizeScopedChatId(visitorId, chatId);
        List<KnowledgeFileInfo> files = listFiles(scopedChatId);
        KnowledgeFileInfo target = files.stream()
                .filter(f -> f.fileId().equals(fileId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("文件不存在: " + fileId));
        return new FileSystemResource(target.filePath());
    }

    public Flux<String> chat(String chatId, String prompt) {
        SearchRequest request = SearchRequest.builder()
                .query(prompt)
                .topK(5)
                .similarityThreshold(0.0)
                .filterExpression("chatId == '" + chatId + "'")
                .build();
        List<Document> documents = searchDocumentsOrFallback(chatId, request);
        String ragPrompt = buildPrompt(prompt, documents);
        return chatClient.prompt()
                .user(ragPrompt)
                .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, RedisChatMemoryReposity.scopedConversationId("pdf", chatId)))
                .stream()
                .content()
                .onErrorMap(ex -> {
                    log.error("PDF 知识库 AI 问答失败。chatId={}", chatId, ex);
                    return new BusinessException(ErrorCode.AI_SERVICE_ERROR, ex);
                });
    }

    public Flux<String> chat(String visitorId, String chatId, String prompt) {
        String scopedChatId = normalizeScopedChatId(visitorId, chatId);
        SearchRequest request = SearchRequest.builder()
                .query(prompt)
                .topK(5)
                .similarityThreshold(0.0)
                .filterExpression("chatId == '" + scopedChatId + "'")
                .build();
        List<Document> documents = searchDocumentsOrFallback(scopedChatId, request);
        String ragPrompt = buildPrompt(prompt, documents);
        return chatClient.prompt()
                .user(ragPrompt)
                .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, RedisChatMemoryReposity.scopedConversationId("pdf", visitorId, chatId)))
                .stream()
                .content()
                .onErrorMap(ex -> {
                    log.error("PDF 知识库 AI 问答失败。scopedChatId={}", scopedChatId, ex);
                    return new BusinessException(ErrorCode.AI_SERVICE_ERROR, ex);
                });
    }

    private List<Document> searchDocumentsOrFallback(String scopedChatId, SearchRequest request) {
        try {
            List<Document> documents = vectorSearchService.search(scopedChatId, request);
            if (!documents.isEmpty()) {
                return documents;
            }
        } catch (RuntimeException ex) {
            log.warn("向量检索失败，回退到 PDF 原文解析。chatId={}", scopedChatId, ex);
        }
        try {
            return fileRepository.getAllFiles(scopedChatId).stream()
                    .flatMap(resource -> {
                        try {
                            return pdfReader.apply(resource).stream()
                                    .map(document -> new Document(document.getText(),
                                            Map.of("chatId", scopedChatId)));
                        } catch (RuntimeException ex) {
                            log.warn("回退解析单个 PDF 失败。chatId={}", scopedChatId, ex);
                            return java.util.stream.Stream.<Document>empty();
                        }
                    })
                    .toList();
        } catch (RuntimeException ex) {
            log.warn("PDF 原文解析也失败，返回空文档列表。chatId={}", scopedChatId, ex);
            return List.of();
        }
    }

    private static List<Document> readPdf(Resource resource) {
        PagePdfDocumentReader reader = new PagePdfDocumentReader(
                resource,
                PdfDocumentReaderConfig.builder()
                        .withPageExtractedTextFormatter(ExtractedTextFormatter.defaults())
                        .withPagesPerDocument(1)
                        .build()
        );
        return reader.get();
    }

    private Document withKnowledgeMetadata(Document document, KnowledgeFileInfo fileInfo) {
        return new Document(
                document.getText(),
                Map.of(
                        "chatId", fileInfo.chatId(),
                        "fileId", fileInfo.fileId(),
                        "fileName", fileInfo.fileName()
                )
        );
    }

    private String buildPrompt(String prompt, List<Document> documents) {
        String context = documents.stream()
                .map(Document::getText)
                .reduce("", (left, right) -> left + "\n\n" + right);
        return """
                请基于下面的PDF资料回答用户问题。
                如果资料中没有答案，请直接说明资料中没有找到相关内容，不要编造。
                PDF资料：
                %s

                用户问题：
                %s
                """.formatted(context, prompt);
    }

    private String normalizeScopedChatId(String visitorId, String chatId) {
        if (visitorId == null || visitorId.isBlank()) {
            throw new IllegalArgumentException("visitorId不能为空");
        }
        if (chatId == null || chatId.isBlank()) {
            throw new IllegalArgumentException("chatId不能为空");
        }
        String scopedPrefix = visitorId.trim() + "__";
        if (chatId.trim().startsWith(scopedPrefix)) {
            return chatId.trim();
        }
        return scopeChatId(visitorId, chatId);
    }

    private String scopeChatId(String visitorId, String chatId) {
        if (visitorId == null || visitorId.isBlank()) {
            throw new IllegalArgumentException("visitorId不能为空");
        }
        if (chatId == null || chatId.isBlank()) {
            throw new IllegalArgumentException("chatId不能为空");
        }
        return visitorId.trim() + "__" + chatId.trim();
    }
}
