package org.zch.agent.chat.dao;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "conversations")
public class Conversation {

    @Id
    private String id;

    private String name;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<Message> messages = new ArrayList<>();

    protected Conversation() {}

    public Conversation(String id, String name, List<Message> messages) {
        this.id = id;
        this.name = name;
        this.messages = new ArrayList<>(messages);
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public List<Message> getMessages() { return new ArrayList<>(messages); }
}
