package org.zch.agent.chat.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.zch.agent.chat.dto.ChatRequest;
import org.zch.agent.chat.dto.ChatResponse;
import org.zch.agent.chat.dto.ConversationResponse;
import org.zch.agent.chat.dto.MessageResponse;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AgentApplicationService {

    private static final Logger log = LoggerFactory.getLogger(AgentApplicationService.class);
    private static final String MOCK_MODEL = "mock-deepseek-v4-flash";

    private final Map<String, List<MessageResponse>> messagesByConversation = new ConcurrentHashMap<>();
    private final Map<String, List<String>> conversationsByUser = new ConcurrentHashMap<>();

    public ChatResponse chat(String userId, ChatRequest request) {
        long startedAt = System.currentTimeMillis();
        String conversationId = request.conversationId() == null || request.conversationId().isBlank()
                ? UUID.randomUUID().toString()
                : request.conversationId();
        String userMessageId = UUID.randomUUID().toString();
        String assistantMessageId = UUID.randomUUID().toString();
        Instant now = Instant.now();
        String reply = "MVP mock reply: " + request.message();
        long tokensUsed = estimateTokens(request.message()) + estimateTokens(reply);

        List<MessageResponse> messages = messagesByConversation.computeIfAbsent(conversationId, key -> new ArrayList<>());
        messages.add(new MessageResponse(userMessageId, "user", request.message(), now));
        messages.add(new MessageResponse(assistantMessageId, "assistant", reply, Instant.now()));
        conversationsByUser.computeIfAbsent(userId, key -> new ArrayList<>()).add(conversationId);

        log.info("tracking conversation event userId={} conversationId={} tokensUsed={} responseTime={}ms",
                userId, conversationId, tokensUsed, System.currentTimeMillis() - startedAt);
        return new ChatResponse(conversationId, assistantMessageId, reply, tokensUsed, MOCK_MODEL);
    }

    public List<ConversationResponse> history(String userId) {
        return conversationsByUser.getOrDefault(userId, List.of()).stream()
                .distinct()
                .map(conversationId -> conversation(userId, conversationId))
                .toList();
    }

    public ConversationResponse conversation(String userId, String conversationId) {
        List<MessageResponse> messages = List.copyOf(messagesByConversation.getOrDefault(conversationId, List.of()));
        Instant updatedAt = messages.isEmpty() ? Instant.EPOCH : messages.get(messages.size() - 1).createdAt();
        return new ConversationResponse(conversationId, updatedAt, messages);
    }

    private long estimateTokens(String text) {
        return Math.max(1, text.length() / 4);
    }
}