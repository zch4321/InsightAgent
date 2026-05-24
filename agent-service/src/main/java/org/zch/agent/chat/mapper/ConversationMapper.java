package org.zch.agent.chat.mapper;

import org.apache.ibatis.annotations.*;
import org.zch.agent.chat.domain.Conversation;
import org.zch.agent.chat.handler.JsonTypeHandler;

import java.util.List;

@Mapper
public interface ConversationMapper {
    @Select("select id, userId, name, messages from conversation where id = #{id}")
    @Results({
            @Result(property = "id", column = "id", id = true),
            @Result(property = "userId", column = "userId"),
            @Result(property = "name", column = "name"),
            @Result(property = "messages", column = "messages", typeHandler = JsonTypeHandler.class)
    })
    Conversation findById(String id);

    @Insert("insert into conversation(id, userId, name, messages) values (#{id}, #{userId}, #{name}, CAST(#{messages, typeHandler=org.zch.agent.chat.handler.JsonTypeHandler} AS jsonb))")
    int insertConversation(Conversation c);

    @Update("update conversation set userId = #{userId}, name = #{name}, messages = CAST(#{messages, typeHandler=org.zch.agent.chat.handler.JsonTypeHandler} AS jsonb) where id = #{id}")
    int updateConversation(Conversation c);

    @Select("select id, userId, name, messages from conversation where userId = #{userId}")
    @Results({
            @Result(property = "id", column = "id", id = true),
            @Result(property = "userId", column = "userId"),
            @Result(property = "name", column = "name"),
            @Result(property = "messages", column = "messages", typeHandler = JsonTypeHandler.class)
    })
    List<Conversation> findByUserId(String userId);
}
