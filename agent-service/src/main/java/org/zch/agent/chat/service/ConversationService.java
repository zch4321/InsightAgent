package org.zch.agent.chat.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.zch.agent.chat.domain.Conversation;
import org.zch.agent.chat.mapper.ConversationMapper;

import java.util.List;
import java.util.Optional;

@Service
public class ConversationService {
    private static final String DEFAULT_CONVERSATION_NAME = "新对话";
    private final ConversationMapper conversationMapper;

    private static final String HISTORY_CACHE_NAME = "agent:history";
    private static final String CONVERSATION_CACHE_NAME = "agent:conversation";

    @Autowired
    public ConversationService(ConversationMapper conversationMapper) {
        this.conversationMapper = conversationMapper;
    }


    @Cacheable(value = HISTORY_CACHE_NAME, key = "#userId")
    public List<Conversation> listConversation(String userId) {
        return conversationMapper.findByUserId(userId).stream().toList();
    }

    @Cacheable(value = CONVERSATION_CACHE_NAME, key = "#id", unless = "#result.isEmpty()")
    public Optional<Conversation> getConversation(String id){
        return conversationMapper.findById(id);
    }

    @CachePut(value = CONVERSATION_CACHE_NAME, key = "#result.id")
    public Conversation createConversation(String id, String userId) {
        Conversation conversation = new Conversation(id, userId, DEFAULT_CONVERSATION_NAME, List.of());
        conversationMapper.insertConversation(conversation);
        return conversation;
    }
}
