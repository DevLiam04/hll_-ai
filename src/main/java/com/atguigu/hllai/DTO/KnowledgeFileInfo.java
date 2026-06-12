package com.atguigu.hllai.DTO;

public record KnowledgeFileInfo(
        String fileId,
        String chatId,
        String fileName,
        String filePath,
        Long fileSize,
        String status
) {
    public KnowledgeFileInfo withStatus(String status) {
        return new KnowledgeFileInfo(fileId, chatId, fileName, filePath, fileSize, status);
    }
}
