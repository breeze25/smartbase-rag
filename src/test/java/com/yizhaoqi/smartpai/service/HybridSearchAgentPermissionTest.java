package com.yizhaoqi.smartpai.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.util.ObjectBuilder;
import com.yizhaoqi.smartpai.client.EmbeddingClient;
import com.yizhaoqi.smartpai.entity.EsDocument;
import com.yizhaoqi.smartpai.model.FileUpload;
import com.yizhaoqi.smartpai.model.User;
import com.yizhaoqi.smartpai.repository.FileUploadRepository;
import com.yizhaoqi.smartpai.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class HybridSearchAgentPermissionTest {
    @Test
    @SuppressWarnings("unchecked")
    void usesPermissionOnBothEsBranchesAndRejectsStaleFileMetadata() throws Exception {
        var service = new HybridSearchService();
        var es = mock(ElasticsearchClient.class);
        var embedding = mock(EmbeddingClient.class);
        var users = mock(UserRepository.class);
        var tags = mock(OrgTagCacheService.class);
        var files = mock(FileUploadRepository.class);
        ReflectionTestUtils.setField(service, "esClient", es);
        ReflectionTestUtils.setField(service, "embeddingClient", embedding);
        ReflectionTestUtils.setField(service, "userRepository", users);
        ReflectionTestUtils.setField(service, "orgTagCacheService", tags);
        ReflectionTestUtils.setField(service, "fileUploadRepository", files);

        var alice = new User();
        alice.setId(1L);
        alice.setUsername("alice");
        when(users.findByUsername("alice")).thenReturn(Optional.of(alice));
        when(tags.resolveEffectiveTags(alice)).thenReturn(List.of("TEAM_A"));
        when(embedding.embed(List.of("住宿"))).thenReturn(List.of(new float[]{0.25f}));

        SearchResponse<EsDocument> response = mock(SearchResponse.class, RETURNS_DEEP_STUBS);
        when(response.hits().hits()).thenReturn(List.of(
                hit("permitted", "2"),
                hit("revoked", "2"),
                hit("wrong-owner", "3")
        ));
        when(es.search(any(Function.class), eq(EsDocument.class))).thenAnswer(invocation -> {
            Function<SearchRequest.Builder, ObjectBuilder<SearchRequest>> builder = invocation.getArgument(0);
            SearchRequest request = builder.apply(new SearchRequest.Builder()).build();
            var textPermission = request.query().bool().filter().get(0);
            assertSame(textPermission, request.knn().get(0).filter().get(0));
            assertEquals("1", textPermission.bool().minimumShouldMatch());
            assertTrue(textPermission.toString().contains("TEAM_A"));
            return response;
        });
        when(files.findByFileMd5In(anyList())).thenReturn(List.of(
                file("permitted", "2", "TEAM_A"),
                file("revoked", "2", "TEAM_B"),
                file("wrong-owner", "2", "TEAM_A")
        ));

        var results = service.searchForAgent("住宿", "alice", 4);

        assertEquals(1, results.size());
        assertEquals("permitted", results.get(0).getFileMd5());
        assertEquals("permitted.txt", results.get(0).getFileName());
        verify(es).search(any(Function.class), eq(EsDocument.class));
    }

    private Hit<EsDocument> hit(String md5, String owner) {
        var document = new EsDocument(md5, md5, 1, "住宿制度", new float[]{0.25f}, "test", owner, "TEAM_A", false);
        return Hit.of(hit -> hit.index("knowledge_base").id(md5).source(document).score(1.0));
    }

    private FileUpload file(String md5, String owner, String tag) {
        var file = new FileUpload();
        file.setFileMd5(md5);
        file.setFileName(md5 + ".txt");
        file.setUserId(owner);
        file.setOrgTag(tag);
        file.setStatus(1);
        return file;
    }
}
