package org.zch.agent.chat.handler;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageJsonCodec;
import dev.langchain4j.data.message.JacksonChatMessageJsonCodec;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.*;
import java.util.List;

public class JsonTypeHandler extends BaseTypeHandler<List<ChatMessage>> {
    private static final ChatMessageJsonCodec CODEC = new JacksonChatMessageJsonCodec();

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, List<ChatMessage> parameter, JdbcType jdbcType) throws SQLException {
        try {
            ps.setString(i, CODEC.messagesToJson(parameter));
        } catch (Exception e) {
            throw new SQLException("Error converting Object to JSON string", e);
        }
    }

    @Override
    public List<ChatMessage> getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return toMessages(rs.getString(columnName));
    }

    @Override
    public List<ChatMessage> getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return toMessages(rs.getString(columnIndex));
    }

    @Override
    public List<ChatMessage> getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return toMessages(cs.getString(columnIndex));
    }

    private List<ChatMessage> toMessages(String content) throws SQLException {
        try {
            return CODEC.messagesFromJson(content);
        } catch (Exception e) {
            throw new SQLException("Error converting JSON string to Object", e);
        }
    }
}
