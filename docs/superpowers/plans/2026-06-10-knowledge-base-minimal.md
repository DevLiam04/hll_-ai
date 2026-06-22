# Knowledge Base Minimal Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a minimal ChatPDF-style backend flow for uploading PDFs, importing them into a Redis-backed vector store, downloading uploaded files, and asking questions against a chat's uploaded documents.

**Architecture:** Keep the existing Spring AI chat controllers intact. Add a focused knowledge controller and service, store original PDFs on local disk, store chat-to-file mapping and file metadata in Redis, and use Spring AI `VectorStore` for document ingestion/search.

**Tech Stack:** Spring Boot 4, Spring AI, Redis/Redis Stack, PDF document reader, Maven, JUnit/MockMvc.

---

### Task 1: Add controller-level tests

**Files:**
- Create: `src/test/java/com/atguigu/hllai/controller/KnowledgeControllerTest.java`
- Create: `src/test/java/com/atguigu/hllai/service/KnowledgeServiceTest.java`

- [ ] Write tests for upload, file list, download, and chat streaming endpoints.
- [ ] Write tests for service prompt construction and file metadata flow with mocked collaborators.
- [ ] Run focused tests and confirm they fail because the controller/service do not exist.

### Task 2: Add minimal knowledge service and repository implementation

**Files:**
- Create: `src/main/java/com/atguigu/hllai/DTO/KnowledgeFileInfo.java`
- Create: `src/main/java/com/atguigu/hllai/repository/RedisFileRepository.java`
- Create: `src/main/java/com/atguigu/hllai/service/KnowledgeService.java`
- Create: `src/main/java/com/atguigu/hllai/controller/KnowledgeController.java`
- Modify: `src/main/java/com/atguigu/hllai/repository/FileRepository.java`

- [ ] Implement local PDF persistence under `uploads/knowledge`.
- [ ] Store chat/file mapping in Redis.
- [ ] Read PDFs with `PagePdfDocumentReader`.
- [ ] Add metadata `chatId`, `fileId`, `fileName` before adding documents to `VectorStore`.
- [ ] Query `VectorStore` with a `chatId` filter and build a compact RAG prompt.

### Task 3: Configure Redis vector store

**Files:**
- Modify: `pom.xml`
- Modify: `src/main/resources/application.yaml`
- Modify: `src/main/java/com/atguigu/hllai/config/CommonConfiguration.java`

- [ ] Enable Spring AI Redis Vector Store starter.
- [ ] Configure Redis vector index name, prefix, schema initialization, and 1024 dimensions.
- [ ] Remove the explicit `SimpleVectorStore` bean so Redis auto-configuration can provide the `VectorStore`.

### Task 4: Verify

**Files:**
- Existing tests plus new tests.

- [ ] Run focused tests.
- [ ] Run `.\mvnw.cmd test`.
- [ ] If integration tests fail because Redis Stack, model API, or environment variables are missing, report that clearly with the passing unit-test evidence.
