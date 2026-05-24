package org.zch.agent.chat.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.zch.agent.chat.domain.Conversation;
import org.zch.agent.chat.mapper.ConversationMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class ConversationService {
    private static final String DEFAULT_CONVERSATION_NAME = "新对话";
    private final ConversationMapper conversationMapper;

    private static final String HISTORY_CACHE_NAME = "agent:history:v4";
    private static final String CONVERSATION_CACHE_NAME = "agent:conversation:v4";

    @Autowired
    public ConversationService(ConversationMapper conversationMapper) {
        this.conversationMapper = conversationMapper;
    }


    @Cacheable(value = HISTORY_CACHE_NAME, key = "#p0")
    public List<Conversation> listConversation(String userId) {
        return conversationMapper.findByUserId(userId).stream().toList();
    }

    @Cacheable(value = CONVERSATION_CACHE_NAME, key = "#p0", condition = "#p0 != null", unless = "#result == null || #result.isEmpty()")
    public Optional<Conversation> getConversation(String id){
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(conversationMapper.findById(id));
    }

    @Caching(
            put = @CachePut(value = CONVERSATION_CACHE_NAME, key = "#result.id"),
            evict = @CacheEvict(value = HISTORY_CACHE_NAME, key = "#userId")
    )
    public Conversation createConversation(String id, String userId) {
        Conversation conversation = new Conversation(id, userId, DEFAULT_CONVERSATION_NAME, new ArrayList<>());
        conversationMapper.insertConversation(conversation);
        return conversation;
    }

    @Caching(
            put = @CachePut(value = CONVERSATION_CACHE_NAME, key = "#conversation.id"),
            evict = @CacheEvict(value = HISTORY_CACHE_NAME, key = "#conversation.userId")
    )
    public Conversation saveConversation(Conversation conversation) {
        conversationMapper.updateConversation(conversation);
        return conversation;
    }
}
