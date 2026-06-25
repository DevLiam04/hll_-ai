package com.atguigu.hllai.repository;

import com.atguigu.hllai.DTO.KnowledgeFileInfo;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface FileRepository {
    /**
     * 保存文件，并记录会话id与文件之间的映射关系
     */
    KnowledgeFileInfo save(String chatId, MultipartFile file);

    /**
     * 根据chatId获取最近上传的文件
     */
    Resource getFile(String chatId);

    /**
     * 根据chatId获取所有文件的Resource列表
     */
    List<Resource> getAllFiles(String chatId);

    /**
     * 根据chatId获取文件列表
     */
    List<KnowledgeFileInfo> listFiles(String chatId);

    /**
     * 删除指定文件
     */
    KnowledgeFileInfo deleteFile(String chatId, String fileId);
}
