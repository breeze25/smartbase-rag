package com.yizhaoqi.smartpai.controller;

import com.yizhaoqi.smartpai.service.KnowledgeAgentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/chat/agent")
public class KnowledgeAgentController {
    private static final Logger logger = LoggerFactory.getLogger(KnowledgeAgentController.class);
    private final KnowledgeAgentService agent;

    public KnowledgeAgentController(KnowledgeAgentService agent) {
        this.agent = agent;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> answer(@Valid @RequestBody Question question, Principal principal) {
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("code", 401, "message", "请先登录"));
        }
        try {
            return ResponseEntity.ok(Map.of("code", 200, "message", "success",
                    "data", agent.answer(question.message().strip(), principal.getName())));
        } catch (RuntimeException e) {
            logger.warn("知识库 Agent 问答失败，错误类型: {}", e.getClass().getSimpleName());
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("code", 502, "message", "知识库 Agent 暂时无法回答，请稍后重试"));
        }
    }

    public record Question(@NotBlank @Size(max = 2000) String message) {}
}
