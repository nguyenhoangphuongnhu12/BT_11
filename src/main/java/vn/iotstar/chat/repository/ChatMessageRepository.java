package vn.iotstar.chat.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import vn.iotstar.chat.entity.ChatMessage;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

	List<ChatMessage> findByConversationIdOrderBySentAtAscIdAsc(Long conversationId);

	Optional<ChatMessage> findFirstByConversationIdOrderBySentAtDescIdDesc(Long conversationId);
}
