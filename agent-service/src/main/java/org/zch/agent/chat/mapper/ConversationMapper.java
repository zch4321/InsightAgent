package org.zch.agent.chat.mapper;

import org.apache.ibatis.annotations.*;
import org.zch.agent.chat.domain.Conversation;
import org.zch.agent.chat.handler.JsonTypeHandler;

import java.util.List;
import java.util.Optional;

@Mapper
public interface ConversationMapper {
    @Select("select id, userId, name, messages from conversation where id = #{id}")
    @Results({
            @Result(property = "id", column = "id", id = true),
            @Result(property = "userId", column = "userId"),
            @Result(property = "name", column = "name"),
            @Result(property = "messages", column = "messages", typeHandler = JsonTypeHandler.class)
    })
    Optional<Conversation> findById(String id);

    @Insert("insert into conversation(id, userId, name, messages) values (#{id}, #{userId}, #{name}, #{messages, typeHandler=org.zch.agent.chat.handler.JsonTypeHandler})")
    int insertConversation(Conversation c);

    @Select("select id, name, messages from conversation where userId = #{userId}")
    List<Conversation> findByUserId(String userId);
}
