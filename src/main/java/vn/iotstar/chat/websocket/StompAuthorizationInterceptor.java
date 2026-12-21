package vn.iotstar.chat.websocket;

import java.security.Principal;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;

/**
 * Phân quyền ở tầng STOMP: kiểm tra mọi frame SUBSCRIBE và SEND từ client
 * trước khi tới controller/broker.
 * <ul>
 * <li>Khách chỉ subscribe được topic của CHÍNH phiên chat của mình.</li>
 * <li>Topic danh sách phiên ({@code /topic/agent/**}) chỉ dành cho nhân viên.</li>
 * <li>{@code /topic/presence} (nhân viên online/offline) ai cũng nghe được.</li>
 * <li>Client chỉ được SEND tới {@code /app/customer/**} hoặc
 * {@code /app/agent/**} đúng vai trò; KHÔNG được SEND thẳng vào
 * {@code /topic/...} (nếu không chặn, client có thể giả mạo tin nhắn phát
 * trực tiếp qua broker mà không qua kiểm tra của server).</li>
 * </ul>
 */
public class StompAuthorizationInterceptor implements ChannelInterceptor {

	@Override
	public Message<?> preSend(Message<?> message, MessageChannel channel) {
		StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
		if (accessor == null || accessor.getCommand() == null) {
			return message;
		}
		StompCommand command = accessor.getCommand();
		if (command == StompCommand.SUBSCRIBE) {
			checkSubscribe(principalOf(accessor), accessor.getDestination());
		} else if (command == StompCommand.SEND) {
			checkSend(principalOf(accessor), accessor.getDestination());
		}
		return message;
	}

	static void checkSubscribe(ChatPrincipal p, String destination) {
		if (destination == null) {
			throw denied("Thiếu destination");
		}
		if (destination.equals("/user" + Destinations.USER_ERRORS_QUEUE)
				|| destination.equals(Destinations.PRESENCE_TOPIC)) {
			return;
		}
		if (destination.equals(Destinations.AGENT_CONVERSATIONS_TOPIC)) {
			if (p.isAgent()) {
				return;
			}
			throw denied(destination);
		}
		Long conversationId = Destinations.parseConversationId(destination);
		if (conversationId != null && (p.isAgent() || conversationId.equals(p.conversationId()))) {
			return;
		}
		throw denied(destination);
	}

	static void checkSend(ChatPrincipal p, String destination) {
		if (destination != null) {
			if (p.isCustomer() && destination.startsWith(Destinations.APP_PREFIX + "/customer/")) {
				return;
			}
			if (p.isAgent() && destination.startsWith(Destinations.APP_PREFIX + "/agent/")) {
				return;
			}
		}
		throw denied(String.valueOf(destination));
	}

	private static ChatPrincipal principalOf(StompHeaderAccessor accessor) {
		Principal user = accessor.getUser();
		if (user instanceof ChatPrincipal p) {
			return p;
		}
		throw denied("Kết nối chưa xác thực");
	}

	private static MessageDeliveryException denied(String what) {
		return new MessageDeliveryException("Không có quyền truy cập: " + what);
	}
}
