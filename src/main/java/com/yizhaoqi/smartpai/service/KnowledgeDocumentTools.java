package com.yizhaoqi.smartpai.service;

import com.yizhaoqi.smartpai.entity.SearchResult;
import com.yizhaoqi.smartpai.model.FileUpload;
import com.yizhaoqi.smartpai.model.User;
import com.yizhaoqi.smartpai.repository.DocumentVectorRepository;
import com.yizhaoqi.smartpai.repository.FileUploadRepository;
import com.yizhaoqi.smartpai.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class KnowledgeDocumentTools {
    private final UserRepository users;
    private final FileUploadRepository files;
    private final DocumentVectorRepository chunks;
    private final OrgTagCacheService tags;

    public KnowledgeDocumentTools(UserRepository users, FileUploadRepository files,
                                  DocumentVectorRepository chunks, OrgTagCacheService tags) {
        this.users = users;
        this.files = files;
        this.chunks = chunks;
        this.tags = tags;
    }

    public List<FileUpload> findDocuments(String username, String name) {
        User user = currentUser(username);
        String userId = user.getId().toString();
        List<String> effectiveTags = tags.resolveEffectiveTags(user);
        return files.findReadableByName(userId, effectiveTags, name, PageRequest.of(0, 6))
                .stream().filter(file -> file.isReadableBy(userId, effectiveTags)).toList();
    }

    public List<SearchResult> readDocument(String username, long fileId, int startChunk) {
        User user = currentUser(username);
        FileUpload file = files.findById(fileId)
                .filter(candidate -> candidate.isReadableBy(user.getId().toString(), tags.resolveEffectiveTags(user)))
                .orElse(null);
        if (file == null) {
            return List.of();
        }
        return chunks.findReadableChunks(file.getFileMd5(), file.getUserId(), startChunk, PageRequest.of(0, 3))
                .stream()
                .map(chunk -> new SearchResult(file.getFileMd5(), chunk.getChunkId(), chunk.getTextContent(),
                        null, file.getUserId(), file.getOrgTag(), file.isPublic(), file.getFileName()))
                .toList();
    }

    private User currentUser(String username) {
        return users.findByUsername(username).orElseThrow(() -> new IllegalStateException("用户不存在"));
    }
}
