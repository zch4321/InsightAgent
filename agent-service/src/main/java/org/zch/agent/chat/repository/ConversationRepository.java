package org.zch.agent.chat.repository;

import org.springframework.data.repository.CrudRepository;
import org.springframework.stereotype.Repository;
import org.zch.agent.chat.dao.Conversation;

@Repository
public interface ConversationRepository extends CrudRepository<Conversation, String> {

}