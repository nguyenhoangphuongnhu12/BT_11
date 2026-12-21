package vn.iotstar.chat.service;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import lombok.RequiredArgsConstructor;
import vn.iotstar.chat.dto.ChatMessageDto;
import vn.iotstar.chat.dto.ConversationEvent;
import vn.iotstar.chat.dto.TypingEvent;
import vn.iotstar.chat.websocket.Destinations;

/**
 * Đẩy dữ liệu từ server xuống các client đang subscribe (server push).
 * <p>
 * Tin nhắn và sự kiện phiên chỉ được phát SAU KHI transaction lưu DB commit
 * thành công, để client không bao giờ nhận một tin nhắn đã bị rollback.
 */
@Component
@RequiredArgsConstructor
public class ChatNotifier {

	private final SimpMessagingTemplate messagingTemplate;

	@TransactionalEventListener(fallbackExecution = true)
	public void onMessage(ChatMessageDto message) {
		messagingTemplate.convertAndSend(Destinations.conversation(message.conversationId()), message);
	}

	@TransactionalEventListener(fallbackExecution = true)
	public void onConversationChanged(ConversationEvent event) {
		messagingTemplate.convertAndSend(Destinations.AGENT_CONVERSATIONS_TOPIC, event);
		messagingTemplate.convertAndSend(Destinations.conversationStatus(event.conversation().id()),
				event.conversation());
	}

	/** Sự kiện "đang nhập" không lưu DB nên gửi ngay. */
	public void typing(TypingEvent event) {
		messagingTemplate.convertAndSend(Destinations.conversationTyping(event.conversationId()), event);
	}
}
