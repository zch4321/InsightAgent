package org.zch.agent.chat.service;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.output.TokenUsage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.zch.agent.chat.domain.Conversation;
import org.zch.agent.chat.tracking.TrackingClient;


import java.util.ArrayList;
import java.util.List;

@Service
public class AgentApplicationService {

    private static final Logger log = LoggerFactory.getLogger(AgentApplicationService.class);
    private static final String MODEL_NAME = "deepseek-v4-flash";
    private final ConversationService conversationService;
    private final TrackingClient trackingClient;

    @Autowired
    public AgentApplicationService(
            ConversationService conversationService,
            TrackingClient trackingClient
    ) {
        this.conversationService = conversationService;
        this.trackingClient = trackingClient;
    }

    public List<ChatMessage> chat(
            String userId,
            String conversationId,
            String userMessage,
            String apikey
    ) {
        long startTime = System.currentTimeMillis();
        long tokensUsed = 0;
        ChatModel chatModel = OpenAiChatModel
                .builder()
                .modelName(MODEL_NAME)
                .apiKey(apikey)
                .baseUrl("https://api.deepseek.com")
                .build();
        Conversation conversation = conversationService.getConversation(conversationId)
                .orElseGet(() -> conversationService.createConversation(conversationId, userId));
        List<ChatMessage> messages = conversation.getMessages();
        if (messages == null) {
            messages = new ArrayList<>();
            conversation.setMessages(messages);
        }

        ChatMessage userChatMessage = UserMessage.from(userMessage);
        List<ChatMessage> requestMessages = new ArrayList<>(messages);
        requestMessages.add(userChatMessage);

        log.info("Calling model for conversationId={}, historyMessageCount={}, requestMessageCount={}",
                conversationId,
                messages.size(),
                requestMessages.size());

        try {
            ChatResponse response = chatModel.chat(requestMessages);
            tokensUsed = extractTokensUsed(response);
            messages.add(userChatMessage);
            messages.add(response.aiMessage());
            return conversationService.saveConversation(conversation).getMessages();
        } finally {
            trackingClient.reportConversationEvent(userId, tokensUsed, MODEL_NAME, System.currentTimeMillis() - startTime);
        }
    }

    private long extractTokensUsed(ChatResponse response) {
        if (response == null) {
            return 0;
        }
        TokenUsage tokenUsage = response.tokenUsage();
        if (tokenUsage == null || tokenUsage.totalTokenCount() == null) {
            return 0;
        }
        return tokenUsage.totalTokenCount();
    }
}