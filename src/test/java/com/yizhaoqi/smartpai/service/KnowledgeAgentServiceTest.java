package com.yizhaoqi.smartpai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yizhaoqi.smartpai.client.DeepSeekClient;
import com.yizhaoqi.smartpai.entity.SearchResult;
import com.yizhaoqi.smartpai.model.FileUpload;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class KnowledgeAgentServiceTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final DeepSeekClient model = mock(DeepSeekClient.class);
    private final HybridSearchService search = mock(HybridSearchService.class);
    private final KnowledgeDocumentTools documents = mock(KnowledgeDocumentTools.class);
    private final KnowledgeAgentService agent = new KnowledgeAgentService(model, search, documents, mapper);

    @Test
    void executesTwoModelSelectedSearchesAndReturnsEvidence() throws Exception {
        when(search.searchForAgent("北京 住宿", "alice", 4))
                .thenReturn(List.of(new SearchResult("beijing", 1, "北京上限 600 元", 1.0, "北京制度")));
        when(search.searchForAgent("上海 住宿", "alice", 4))
                .thenReturn(List.of(new SearchResult("shanghai", 1, "上海上限 700 元", 1.0, "上海制度")));
        JsonNode beijing = toolReply("call-1", "北京 住宿");
        JsonNode shanghai = toolReply("call-2", "上海 住宿");
        JsonNode finalReply = mapper.createObjectNode().put("content", "北京 600 元 [1]，上海 700 元 [2]。");
        when(model.completeWithTools(anyList(), anyList(), eq(true), any())).thenAnswer(invocation -> {
            List<Map<String, Object>> messages = invocation.getArgument(0);
            if (messages.size() == 2) return beijing;
            assertEquals("call-1", messages.get(3).get("tool_call_id"));
            assertTrue(messages.get(3).get("content").toString().contains("北京上限 600 元"));
            if (messages.size() == 4) return shanghai;
            assertEquals("call-2", messages.get(5).get("tool_call_id"));
            assertTrue(messages.get(5).get("content").toString().contains("上海上限 700 元"));
            return finalReply;
        });

        var answer = agent.answer("分别比较北京和上海的住宿限额", "alice");

        assertEquals(List.of("北京 住宿", "上海 住宿"), answer.searches());
        assertEquals(List.of(new KnowledgeAgentService.Source(1, "北京制度", 1),
                new KnowledgeAgentService.Source(2, "上海制度", 1)), answer.sources());
        assertEquals(finalReply.get("content").asText(), answer.answer());
    }

    @Test
    void rejectsToolArgumentsThatAttemptToSetIdentity() throws Exception {
        var reply = mapper.createObjectNode();
        reply.putArray("tool_calls").addObject().put("id", "call-1").put("type", "function")
                .putObject("function").put("name", "search_knowledge")
                .put("arguments", "{\"query\":\"住宿费\",\"userId\":\"another-user\"}");
        when(model.completeWithTools(anyList(), anyList(), eq(true), any())).thenReturn(
                reply, mapper.createObjectNode().put("content", "模型自行猜测的答案"));

        var answer = agent.answer("住宿费是多少", "alice");

        verifyNoInteractions(search);
        assertTrue(answer.sources().isEmpty());
        assertTrue(answer.answer().contains("没有找到足够的知识库依据"));
    }

    @Test
    void stopsToolCallsAtTheBudgetAndAvoidsRerunningTheSameQuery() throws Exception {
        JsonNode searchReply = toolReply("call-1", "住宿费");
        when(model.completeWithTools(anyList(), anyList(), eq(true), any())).thenReturn(searchReply);
        when(model.completeWithTools(anyList(), anyList(), eq(false), any())).thenReturn(
                mapper.createObjectNode().put("content", "无结果"));

        var answer = agent.answer("住宿费是多少", "alice");

        verify(model, times(5)).completeWithTools(anyList(), anyList(), eq(true), any());
        verify(model).completeWithTools(anyList(), anyList(), eq(false), any());
        verify(search).searchForAgent("住宿费", "alice", 4);
        assertEquals(List.of("住宿费"), answer.searches());
        assertTrue(answer.sources().isEmpty());
        assertEquals(List.of("empty", "reused", "reused", "reused", "reused"),
                answer.steps().stream().map(KnowledgeAgentService.ToolStep::status).toList());
    }

    @Test
    void findsThenReadsDocumentAndShowsOnlyCitedPassages() throws Exception {
        var document = new FileUpload();
        document.setId(82L);
        document.setUserId("1");
        document.setFileMd5("abc");
        document.setFileName("差旅制度.pdf");
        when(documents.findDocuments("alice", "差旅制度")).thenReturn(List.of(document));
        when(documents.readDocument("alice", 82L, 0))
                .thenReturn(List.of(new SearchResult("abc", 0, "出差需提前审批", 1.0, "差旅制度.pdf")));
        when(model.completeWithTools(anyList(), anyList(), eq(true), any())).thenAnswer(invocation -> {
            List<Map<String, Object>> messages = invocation.getArgument(0);
            if (messages.size() == 2) {
                return toolReply("catalog", "find_documents", Map.of("name", "差旅制度"));
            }
            assertTrue(messages.get(3).get("content").toString().contains("\"document_id\":\"D1\""));
            if (messages.size() == 4) {
                return toolReply("read", "read_document", Map.of("document_id", "D1", "start_chunk", 0));
            }
            assertTrue(messages.get(5).get("content").toString().contains("出差需提前审批"));
            return mapper.createObjectNode().put("content", "出差需提前审批 [2]。");
        });

        var answer = agent.answer("请概括差旅制度的开头", "alice");

        assertEquals("出差需提前审批 [2]。", answer.answer());
        assertEquals(List.of(new KnowledgeAgentService.Source(2, "差旅制度.pdf", 0)), answer.sources());
        assertEquals(List.of("find_documents", "read_document"),
                answer.steps().stream().map(KnowledgeAgentService.ToolStep::tool).toList());
        verifyNoInteractions(search);
    }

    @Test
    void rejectsDocumentHandleNotIssuedThisTurn() throws Exception {
        when(model.completeWithTools(anyList(), anyList(), eq(true), any())).thenReturn(
                toolReply("read", "read_document", Map.of("document_id", "D2", "start_chunk", 0)),
                mapper.createObjectNode().put("content", "未查到"));

        var answer = agent.answer("打开一个文件", "alice");

        assertEquals("rejected", answer.steps().get(0).status());
        verifyNoInteractions(documents, search);
    }

    @Test
    void catalogMetadataAloneDoesNotSupportAnAnswerAboutContents() throws Exception {
        var document = new FileUpload();
        document.setId(82L);
        document.setUserId("1");
        document.setFileMd5("abc");
        document.setFileName("差旅制度.pdf");
        when(documents.findDocuments("alice", "差旅")).thenReturn(List.of(document));
        when(model.completeWithTools(anyList(), anyList(), eq(true), any())).thenReturn(
                toolReply("catalog", "find_documents", Map.of("name", "差旅")),
                mapper.createObjectNode().put("content", "所有差旅全额报销 [1]。"));

        var answer = agent.answer("差旅怎么报销", "alice");

        assertTrue(answer.answer().contains("本轮取得的是文件目录"));
        assertFalse(answer.answer().contains("全额"));
        assertEquals(List.of(new KnowledgeAgentService.Source(1, "差旅制度.pdf", null)), answer.sources());
    }

    @Test
    void suppressesAnswerWithUnverifiedCitations() throws Exception {
        when(search.searchForAgent("差旅", "alice", 4))
                .thenReturn(List.of(new SearchResult("doc", 1, "需提前审批", 1.0, "差旅制度")));
        when(model.completeWithTools(anyList(), anyList(), eq(true), any())).thenReturn(
                toolReply("call-1", "差旅"),
                mapper.createObjectNode().put("content", "费率 900 元 [99]。"));

        var answer = agent.answer("差旅费率是多少", "alice");

        assertTrue(answer.answer().contains("引用未通过核对"));
        assertFalse(answer.answer().contains("900"));
        assertEquals(List.of(new KnowledgeAgentService.Source(1, "差旅制度", 1)), answer.sources());
    }

    @Test
    void recordsToolFailureAndLetsTheModelUseAnotherTool() throws Exception {
        when(search.searchForAgent("差旅", "alice", 4)).thenThrow(new IllegalStateException("offline"));
        when(model.completeWithTools(anyList(), anyList(), eq(true), any())).thenReturn(
                toolReply("call-1", "差旅"),
                toolReply("call-2", "find_documents", Map.of("name", "差旅")),
                mapper.createObjectNode().put("content", "未找到"));

        var answer = agent.answer("差旅费率是多少", "alice");

        assertEquals(List.of("error", "empty"),
                answer.steps().stream().map(KnowledgeAgentService.ToolStep::status).toList());
        assertTrue(answer.answer().contains("工具执行失败"));
    }

    private JsonNode toolReply(String id, String query) throws Exception {
        return toolReply(id, "search_knowledge", Map.of("query", query));
    }

    private JsonNode toolReply(String id, String name, Map<String, Object> arguments) throws Exception {
        var reply = mapper.createObjectNode();
        reply.putArray("tool_calls").addObject().put("id", id).put("type", "function")
                .putObject("function").put("name", name)
                .put("arguments", mapper.writeValueAsString(arguments));
        return reply;
    }
}
