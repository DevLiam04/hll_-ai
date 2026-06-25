package com.atguigu.hllai.controller;

import com.atguigu.hllai.DTO.KnowledgeFileInfo;
import com.atguigu.hllai.service.KnowledgeService;
import com.atguigu.hllai.service.VisitorSessionResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/ai/pdf")
public class KnowledgeController {
    private final KnowledgeService knowledgeService;
    private final VisitorSessionResolver visitorSessionResolver;

    public KnowledgeController(KnowledgeService knowledgeService,
                               VisitorSessionResolver visitorSessionResolver) {
        this.knowledgeService = knowledgeService;
        this.visitorSessionResolver = visitorSessionResolver;
    }

    @PostMapping("/upload")
    public KnowledgeFileInfo upload(@RequestParam String chatId,
                                    @RequestParam MultipartFile file,
                                    HttpServletRequest request,
                                    HttpServletResponse response) {
        // 文件大小验证：限制10MB
        long maxSize = 10 * 1024 * 1024; // 10MB
        if (file.getSize() > maxSize) {
            throw new IllegalArgumentException("文档过大，请上传10MB以内的PDF文件");
        }

        String visitorId = visitorSessionResolver.resolveVisitorId(request, response);
        return knowledgeService.importPdf(visitorId, chatId, file);
    }

    @PostMapping("/upload/{chatId}")
    public KnowledgeFileInfo uploadByPath(@PathVariable String chatId,
                                          @RequestParam MultipartFile file,
                                          HttpServletRequest request,
                                          HttpServletResponse response) {
        // 文件大小验证：限制10MB
        long maxSize = 10 * 1024 * 1024; // 10MB
        if (file.getSize() > maxSize) {
            throw new IllegalArgumentException("文档过大，请上传10MB以内的PDF文件");
        }

        String visitorId = visitorSessionResolver.resolveVisitorId(request, response);
        return knowledgeService.importPdf(visitorId, chatId, file);
    }

    @GetMapping("/files/{chatId}")
    public List<KnowledgeFileInfo> files(@PathVariable String chatId,
                                         HttpServletRequest request,
                                         HttpServletResponse response) {
        String visitorId = visitorSessionResolver.resolveVisitorId(request, response);
        return knowledgeService.listFiles(visitorId, chatId);
    }

    @GetMapping({"/download/{chatId}", "/file/{chatId}"})
    public ResponseEntity<Resource> download(@PathVariable String chatId,
                                             @RequestParam(required = false) String fileId,
                                             HttpServletRequest request,
                                             HttpServletResponse response) {
        String visitorId = visitorSessionResolver.resolveVisitorId(request, response);
        Resource resource = (fileId != null && !fileId.isBlank())
                ? knowledgeService.download(visitorId, chatId, fileId)
                : knowledgeService.download(visitorId, chatId);
        String fileName = resource.getFilename() == null ? "knowledge.pdf" : resource.getFilename();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(fileName, StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .body(resource);
    }

    @DeleteMapping("/file/{chatId}/{fileId}")
    public KnowledgeFileInfo deleteFile(@PathVariable String chatId,
                                         @PathVariable String fileId,
                                         HttpServletRequest request,
                                         HttpServletResponse response) {
        String visitorId = visitorSessionResolver.resolveVisitorId(request, response);
        return knowledgeService.deletePdf(visitorId, chatId, fileId);
    }

    @RequestMapping(value = "/chat", produces = "text/plain;charset=utf-8")
    public Flux<String> chat(String chatId,
                             String prompt,
                             HttpServletRequest request,
                             HttpServletResponse response) {
        String visitorId = visitorSessionResolver.resolveVisitorId(request, response);
        return knowledgeService.chat(visitorId, chatId, prompt);
    }
}
