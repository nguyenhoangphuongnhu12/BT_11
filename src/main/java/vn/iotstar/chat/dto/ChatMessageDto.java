package vn.iotstar.chat.dto;

import java.time.LocalDateTime;

import vn.iotstar.chat.entity.ChatMessage;
import vn.iotstar.chat.entity.SenderType;

/** Tin nhắn gửi xuống trình duyệt qua WebSocket hoặc REST. */
public record ChatMessageDto(Long id, Long conversationId, SenderType senderType, String senderName, String content,
		LocalDateTime sentAt) {

	public static ChatMessageDto from(ChatMessage m) {
		return new ChatMessageDto(m.getId(), m.getConversation().getId(), m.getSenderType(), m.getSenderName(),
				m.getContent(), m.getSentAt());
	}
}
