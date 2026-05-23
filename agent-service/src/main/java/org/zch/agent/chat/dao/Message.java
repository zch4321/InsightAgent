package org.zch.agent.chat.dao;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * content 用 JsonNode，可透明地处理字符串或数组两种 OpenAI 格式，
 * 存入 PostgreSQL jsonb 时原样保留结构。
 */
public class Message {
    private String role;
    private JsonNode content;

    public Message() {}

    public Message(String role, JsonNode content) {
        this.role = role;
        this.content = content;
    }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public JsonNode getContent() { return content; }
    public void setContent(JsonNode content) { this.content = content; }
}
