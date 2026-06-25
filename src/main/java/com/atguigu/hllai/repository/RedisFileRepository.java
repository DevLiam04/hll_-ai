package com.atguigu.hllai.repository;

import com.atguigu.hllai.DTO.KnowledgeFileInfo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Repository
public class RedisFileRepository implements FileRepository {
    private static final String CHAT_FILES_KEY_PREFIX = "hll-ai:knowledge:chat:";
    private static final String CHAT_FILES_KEY_SUFFIX = ":files";
    private static final String FILE_KEY_PREFIX = "hll-ai:knowledge:file:";

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;
    private final Path uploadDir;

    public RedisFileRepository(StringRedisTemplate stringRedisTemplate,
                               ObjectMapper objectMapper,
                               @Value("${hll-ai.knowledge.upload-dir:uploads/knowledge}") String uploadDir) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.objectMapper = objectMapper;
        this.uploadDir = Paths.get(uploadDir);
    }

    @Override
    public KnowledgeFileInfo save(String chatId, MultipartFile file) {
        if (chatId == null || chatId.isBlank()) {
            throw new IllegalArgumentException("chatId不能为空");
        }
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("上传文件不能为空");
        }
        String fileName = cleanFileName(file.getOriginalFilename());
        String fileId = UUID.randomUUID().toString();
        Path chatDir = uploadDir.resolve(chatId);
        Path target = chatDir.resolve(fileId + "-" + fileName);
        try {
            Files.createDirectories(chatDir);
            file.transferTo(target);
        } catch (IOException ex) {
            throw new UncheckedIOException("保存文件失败", ex);
        }

        KnowledgeFileInfo fileInfo = new KnowledgeFileInfo(
                fileId,
                chatId,
                fileName,
                target.toAbsolutePath().toString(),
                file.getSize(),
                "READY"
        );
        stringRedisTemplate.opsForValue().set(fileKey(fileId), objectMapper.writeValueAsString(fileInfo));
        stringRedisTemplate.opsForList().rightPush(chatFilesKey(chatId), fileId);
        return fileInfo;
    }

    @Override
    public Resource getFile(String chatId) {
        KnowledgeFileInfo fileInfo = latestFile(chatId);
        if (fileInfo == null) {
            throw new IllegalArgumentException("当前会话没有上传文件");
        }
        return new FileSystemResource(fileInfo.filePath());
    }

    @Override
    public List<KnowledgeFileInfo> listFiles(String chatId) {
        List<String> fileIds = stringRedisTemplate.opsForList().range(chatFilesKey(chatId), 0, -1);
        if (fileIds == null || fileIds.isEmpty()) {
            return List.of();
        }
        return fileIds.stream()
                .map(this::findFileInfo)
                .filter(Objects::nonNull)
                .toList();
    }

    @Override
    public List<Resource> getAllFiles(String chatId) {
        return listFiles(chatId).stream()
                .<Resource>map(fileInfo -> new FileSystemResource(fileInfo.filePath()))
                .filter(Resource::exists)
                .toList();
    }

    @Override
    public KnowledgeFileInfo deleteFile(String chatId, String fileId) {
        KnowledgeFileInfo fileInfo = findFileInfo(fileId);
        if (fileInfo == null) {
            return null;
        }
        // 删除磁盘文件
        try {
            Files.deleteIfExists(Path.of(fileInfo.filePath()));
        } catch (IOException ex) {
            throw new UncheckedIOException("删除文件失败: " + fileInfo.filePath(), ex);
        }
        // 删除 Redis 记录
        stringRedisTemplate.delete(fileKey(fileId));
        stringRedisTemplate.opsForList().remove(chatFilesKey(chatId), 0, fileId);
        return fileInfo;
    }

    private KnowledgeFileInfo latestFile(String chatId) {
        String fileId = stringRedisTemplate.opsForList().index(chatFilesKey(chatId), -1);
        if (fileId == null) {
            return null;
        }
        return findFileInfo(fileId);
    }

    private KnowledgeFileInfo findFileInfo(String fileId) {
        String json = stringRedisTemplate.opsForValue().get(fileKey(fileId));
        if (json == null || json.isBlank()) {
            return null;
        }
        return objectMapper.readValue(json, new TypeReference<KnowledgeFileInfo>() {});
    }

    private String chatFilesKey(String chatId) {
        return CHAT_FILES_KEY_PREFIX + chatId + CHAT_FILES_KEY_SUFFIX;
    }

    private String fileKey(String fileId) {
        return FILE_KEY_PREFIX + fileId;
    }

    private String cleanFileName(String originalFilename) {
        String fileName = originalFilename == null || originalFilename.isBlank()
                ? "upload.pdf"
                : Paths.get(originalFilename).getFileName().toString();
        if (!fileName.toLowerCase().endsWith(".pdf")) {
            throw new IllegalArgumentException("只支持PDF文件");
        }
        return fileName;
    }
}
