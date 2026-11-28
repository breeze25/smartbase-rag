package com.yizhaoqi.smartpai.service;

import com.yizhaoqi.smartpai.model.DocumentVector;
import com.yizhaoqi.smartpai.model.FileUpload;
import com.yizhaoqi.smartpai.model.User;
import com.yizhaoqi.smartpai.repository.DocumentVectorRepository;
import com.yizhaoqi.smartpai.repository.FileUploadRepository;
import com.yizhaoqi.smartpai.repository.UserRepository;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class KnowledgeDocumentToolsTest {
    private final UserRepository users = mock(UserRepository.class);
    private final FileUploadRepository files = mock(FileUploadRepository.class);
    private final DocumentVectorRepository chunks = mock(DocumentVectorRepository.class);
    private final OrgTagCacheService tags = mock(OrgTagCacheService.class);
    private final KnowledgeDocumentTools tools = new KnowledgeDocumentTools(users, files, chunks, tags);

    @Test
    void checksFreshPermissionBeforeReadingAndUsesExactFileOwner() {
        User user = new User();
        user.setId(1L);
        when(users.findByUsername("alice")).thenReturn(Optional.of(user));
        when(tags.resolveEffectiveTags(user)).thenReturn(List.of("TEAM_B"), List.of("TEAM_A"));
        var file = new FileUpload();
        file.setId(10L);
        file.setFileName("差旅制度.pdf");
        file.setFileMd5("md5");
        file.setUserId("2");
        file.setOrgTag("TEAM_A");
        file.setStatus(1);
        when(files.findById(10L)).thenReturn(Optional.of(file));

        assertTrue(tools.readDocument("alice", 10L, 2).isEmpty());
        verifyNoInteractions(chunks);

        var chunk = new DocumentVector();
        chunk.setChunkId(2);
        chunk.setTextContent("住宿需保留发票");
        when(chunks.findReadableChunks("md5", "2", 2, PageRequest.of(0, 3))).thenReturn(List.of(chunk));
        assertEquals("住宿需保留发票", tools.readDocument("alice", 10L, 2).get(0).getTextContent());
        verify(chunks).findReadableChunks("md5", "2", 2, PageRequest.of(0, 3));
    }

    @Test
    void catalogAndChunkQueriesAreValidHibernateQueries() throws Exception {
        String catalog = FileUploadRepository.class
                .getMethod("findReadableByName", String.class, List.class, String.class, Pageable.class)
                .getAnnotation(Query.class).value();
        String passages = DocumentVectorRepository.class
                .getMethod("findReadableChunks", String.class, String.class, int.class, Pageable.class)
                .getAnnotation(Query.class).value();
        var registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", "org.hibernate.dialect.MySQLDialect")
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", false)
                .build();
        try (var factory = new MetadataSources(registry).addAnnotatedClass(FileUpload.class)
                .addAnnotatedClass(DocumentVector.class).buildMetadata().buildSessionFactory();
             var session = factory.openSession()) {
            session.createQuery(catalog, FileUpload.class).setParameter("userId", "1")
                    .setParameterList("tags", List.of("TEAM_A")).setParameter("name", "差旅");
            session.createQuery(passages, DocumentVector.class).setParameter("md5", "md5")
                    .setParameter("owner", "2").setParameter("start", 0);
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }
}
