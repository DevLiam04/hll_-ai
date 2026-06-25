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
import org.springframework.context.annotation.Lazy;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
                            @Lazy VectorStore vectorStore,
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
        log.info("开始导入PDF文件。chatId={}, fileName={}, size={}MB", chatId, file.getOriginalFilename(), file.getSize() / 1024.0 / 1024.0);

        long startTime = System.currentTimeMillis();
        KnowledgeFileInfo fileInfo = fileRepository.save(chatId, file);
        log.info("PDF文件保存完成，耗时{}ms", System.currentTimeMillis() - startTime);

        startTime = System.currentTimeMillis();
        Resource resource = fileRepository.getFile(chatId);
        List<Document> documents = pdfReader.apply(resource).stream()
                .map(document -> withKnowledgeMetadata(document, fileInfo))
                .toList();
        log.info("PDF文本提取完成，共{}个文档块，耗时{}ms", documents.size(), System.currentTimeMillis() - startTime);

        if (!documents.isEmpty()) {
            try {
                startTime = System.currentTimeMillis();
                log.info("开始生成向量嵌入并存储，文档块数量={}", documents.size());
                vectorStore.add(documents);
                log.info("向量嵌入生成和存储完成，耗时{}ms", System.currentTimeMillis() - startTime);
            } catch (RuntimeException ex) {
                log.warn("向量存储索引失败，文件已保存但索引未建立。chatId={}, fileId={}", chatId, fileInfo.fileId(), ex);
                return fileInfo.withStatus("INDEX_FAILED");
            }
        }
        log.info("PDF文件导入完成。chatId={}, fileId={}", chatId, fileInfo.fileId());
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
                .onErrorResume(ex -> {
                    log.error("PDF 知识库 AI 问答失败。chatId={}", chatId, ex);
                    return localPdfAnswer(prompt, documents);
                });
    }

    public Flux<String> chat(String visitorId, String chatId, String prompt) {
        String scopedChatId = normalizeScopedChatId(visitorId, chatId);
        log.info("PDF知识库问答开始。visitorId={}, chatId={}, scopedChatId={}, prompt={}", visitorId, chatId, scopedChatId, prompt);

        long startTime = System.currentTimeMillis();
        SearchRequest request = SearchRequest.builder()
                .query(prompt)
                .topK(5)
                .similarityThreshold(0.0)
                .filterExpression("chatId == '" + scopedChatId + "'")
                .build();
        List<Document> documents = searchDocumentsOrFallback(scopedChatId, request);
        log.info("向量检索完成，找到{}个相关文档块，耗时{}ms", documents.size(), System.currentTimeMillis() - startTime);

        String ragPrompt = buildPrompt(prompt, documents);
        log.debug("构建RAG提示词完成，提示词长度={}字符", ragPrompt.length());

        return chatClient.prompt()
                .user(ragPrompt)
                .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, RedisChatMemoryReposity.scopedConversationId("pdf", visitorId, chatId)))
                .stream()
                .content()
                .doOnSubscribe(sub -> log.info("开始流式生成回复"))
                .doOnComplete(() -> log.info("流式回复生成完成"))
                .onErrorResume(ex -> {
                    log.error("PDF 知识库 AI 问答失败。scopedChatId={}", scopedChatId, ex);
                    return localPdfAnswer(prompt, documents);
                });
    }

    private List<Document> searchDocumentsOrFallback(String scopedChatId, SearchRequest request) {
        try {
            long startTime = System.currentTimeMillis();
            List<Document> documents = vectorSearchService.search(scopedChatId, request);
            long searchTime = System.currentTimeMillis() - startTime;

            if (!documents.isEmpty()) {
                log.info("向量检索成功，找到{}个文档块，耗时{}ms", documents.size(), searchTime);
                return documents;
            }
            log.warn("向量检索返回空结果，回退到PDF原文解析（每个文件仅前10页）。耗时{}ms", searchTime);
        } catch (RuntimeException ex) {
            log.warn("向量检索失败，回退到 PDF 原文解析（每个文件仅前10页）。chatId={}, error={}", scopedChatId, ex.getMessage());
        }

        try {
            long fallbackStartTime = System.currentTimeMillis();
            List<Document> pdfDocs = fileRepository.getAllFiles(scopedChatId).stream()
                    .flatMap(resource -> {
                        try {
                            return pdfReader.apply(resource).stream()
                                    .limit(10)
                                    .map(document -> new Document(document.getText(),
                                            Map.of("chatId", scopedChatId)));
                        } catch (RuntimeException ex) {
                            log.warn("回退解析单个 PDF 失败。chatId={}", scopedChatId, ex);
                            return java.util.stream.Stream.<Document>empty();
                        }
                    })
                    .toList();
            log.info("PDF原文解析完成（多文件，各限前10页），共{}个文档块，耗时{}ms",
                    pdfDocs.size(), System.currentTimeMillis() - fallbackStartTime);
            return pdfDocs;
        } catch (RuntimeException ex) {
            log.error("PDF 原文解析也失败，返回空文档列表。chatId={}", scopedChatId, ex);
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

    private Flux<String> localPdfAnswer(String prompt, List<Document> documents) {
        List<String> lines = relevantLines(prompt, documents);
        if (lines.isEmpty()) {
            return Flux.just("\u6682\u65f6\u65e0\u6cd5\u8c03\u7528AI\u670d\u52a1\uff0c\u4e5f\u6ca1\u6709\u5728PDF\u8d44\u6599\u4e2d\u627e\u5230\u53ef\u7528\u5185\u5bb9\u3002");
        }
        return Flux.just(String.join("\n", lines));
    }

    private List<String> relevantLines(String prompt, List<Document> documents) {
        List<String> lines = new ArrayList<>();
        for (Document document : documents) {
            document.getText().lines()
                    .map(String::trim)
                    .filter(line -> !line.isBlank())
                    .forEach(lines::add);
        }

        List<String> distinctLines = new ArrayList<>(new LinkedHashSet<>(lines));
        Set<String> keywords = promptKeywords(prompt);
        if (keywords.isEmpty()) {
            return distinctLines.stream().limit(8).toList();
        }

        List<ScoredLine> scoredLines = new ArrayList<>();
        for (int i = 0; i < distinctLines.size(); i++) {
            String line = distinctLines.get(i);
            int score = relevanceScore(line, keywords);
            if (score > 0) {
                scoredLines.add(new ScoredLine(line, score, i));
            }
        }

        if (scoredLines.isEmpty()) {
            return distinctLines.stream().limit(8).toList();
        }

        return scoredLines.stream()
                .sorted(Comparator.comparingInt(ScoredLine::score).reversed()
                        .thenComparingInt(ScoredLine::index))
                .limit(8)
                .map(ScoredLine::line)
                .toList();
    }

    private Set<String> promptKeywords(String prompt) {
        Set<String> keywords = new LinkedHashSet<>();
        String normalized = prompt == null ? "" : prompt.toLowerCase(Locale.ROOT);
        for (String token : normalized.split("[^\\p{IsAlphabetic}\\p{IsDigit}]+")) {
            if (token.length() >= 4) {
                keywords.add(token);
            }
        }
        return keywords;
    }

    private int relevanceScore(String line, Set<String> keywords) {
        String normalized = line.toLowerCase(Locale.ROOT);
        int score = 0;
        for (String keyword : keywords) {
            if (normalized.contains(keyword)) {
                score++;
            }
        }
        return score;
    }

    private record ScoredLine(String line, int score, int index) {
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
