package com.atguigu.hllai.controller;

import com.atguigu.hllai.DTO.KnowledgeFileInfo;
import com.atguigu.hllai.service.KnowledgeService;
import com.atguigu.hllai.service.VisitorSessionResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import reactor.core.publisher.Flux;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class KnowledgeControllerTest {

    private final KnowledgeService knowledgeService = mock(KnowledgeService.class);
    private final VisitorSessionResolver visitorSessionResolver = mock(VisitorSessionResolver.class);

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new KnowledgeController(knowledgeService, visitorSessionResolver))
                .build();
    }

    @Test
    void uploadImportsPdfIntoKnowledgeBase() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "demo.pdf",
                MediaType.APPLICATION_PDF_VALUE,
                "%PDF-1.4".getBytes(StandardCharsets.UTF_8)
        );
        when(visitorSessionResolver.resolveVisitorId(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn("visitor-a");
        when(knowledgeService.importPdf("visitor-a", "chat-1", file))
                .thenReturn(new KnowledgeFileInfo("file-1", "chat-1", "demo.pdf", "D:/tmp/demo.pdf", 8L, "READY"));

        mockMvc.perform(multipart("/ai/pdf/upload")
                        .file(file)
                        .param("chatId", "chat-1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"fileId\":\"file-1\"")))
                .andExpect(content().string(containsString("\"fileName\":\"demo.pdf\"")))
                .andExpect(content().string(containsString("\"status\":\"READY\"")));
    }

    @Test
    void uploadImportsPdfWithChatIdPathUsedByFrontend() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "demo.pdf",
                MediaType.APPLICATION_PDF_VALUE,
                "%PDF-1.4".getBytes(StandardCharsets.UTF_8)
        );
        when(visitorSessionResolver.resolveVisitorId(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn("visitor-a");
        when(knowledgeService.importPdf("visitor-a", "chat-1", file))
                .thenReturn(new KnowledgeFileInfo("file-1", "chat-1", "demo.pdf", "D:/tmp/demo.pdf", 8L, "READY"));

        mockMvc.perform(multipart("/ai/pdf/upload/chat-1")
                        .file(file))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"chatId\":\"chat-1\"")))
                .andExpect(content().string(containsString("\"fileName\":\"demo.pdf\"")));
    }

    @Test
    void listsFilesByChatId() throws Exception {
        when(visitorSessionResolver.resolveVisitorId(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn("visitor-a");
        when(knowledgeService.listFiles("visitor-a", "chat-1"))
                .thenReturn(List.of(new KnowledgeFileInfo("file-1", "chat-1", "demo.pdf", "D:/tmp/demo.pdf", 8L, "READY")));

        mockMvc.perform(get("/ai/pdf/files/chat-1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"fileId\":\"file-1\"")))
                .andExpect(content().string(containsString("\"fileName\":\"demo.pdf\"")));
    }

    @Test
    void downloadsLatestFileByChatId() throws Exception {
        ByteArrayResource resource = new ByteArrayResource("pdf-content".getBytes(StandardCharsets.UTF_8)) {
            @Override
            public String getFilename() {
                return "demo.pdf";
            }
        };
        when(visitorSessionResolver.resolveVisitorId(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn("visitor-a");
        when(knowledgeService.download("visitor-a", "chat-1")).thenReturn(resource);

        mockMvc.perform(get("/ai/pdf/download/chat-1"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("demo.pdf")))
                .andExpect(content().bytes("pdf-content".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void downloadsLatestFileByFrontendFilePath() throws Exception {
        ByteArrayResource resource = new ByteArrayResource("pdf-content".getBytes(StandardCharsets.UTF_8)) {
            @Override
            public String getFilename() {
                return "demo.pdf";
            }
        };
        when(visitorSessionResolver.resolveVisitorId(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn("visitor-a");
        when(knowledgeService.download("visitor-a", "chat-1")).thenReturn(resource);

        mockMvc.perform(get("/ai/pdf/file/chat-1"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("demo.pdf")))
                .andExpect(content().bytes("pdf-content".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void chatsWithKnowledgeBase() throws Exception {
        when(visitorSessionResolver.resolveVisitorId(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn("visitor-a");
        when(knowledgeService.chat("visitor-a", "chat-1", "what is this pdf about?"))
                .thenReturn(Flux.just("answer ", "from pdf"));

        MvcResult result = mockMvc.perform(post("/ai/pdf/chat")
                        .param("chatId", "chat-1")
                        .param("prompt", "what is this pdf about?"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().string("answer from pdf"));
    }
}
