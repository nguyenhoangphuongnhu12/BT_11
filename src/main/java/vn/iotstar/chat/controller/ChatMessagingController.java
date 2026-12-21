package vn.iotstar.chat.controller;

import java.security.Principal;

import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Controller;

import lombok.RequiredArgsConstructor;
import vn.iotstar.chat.dto.ErrorMessage;
import vn.iotstar.chat.dto.SendMessageRequest;
import vn.iotstar.chat.dto.TypingEvent;
import vn.iotstar.chat.entity.SenderType;
import vn.iotstar.chat.exception.ChatException;
import vn.iotstar.chat.service.ChatNotifier;
import vn.iotstar.chat.service.ChatService;
import vn.iotstar.chat.websocket.ChatPrincipal;
import vn.iotstar.chat.websocket.Destinations;

/**
 * Xử lý các frame STOMP SEND client gửi tới /app/... (tương tự @RequestMapping
 * nhưng cho WebSocket). Người gửi luôn lấy từ Principal của kết nối.
 * <p>
 * Kết quả không trả trực tiếp mà được {@code ChatNotifier} phát lên topic của
 * phiên chat, để mọi bên đang subscribe (khách + nhân viên) đều nhận.
 */
@Controller
@RequiredArgsConstructor
public class ChatMessagingController {

	private final ChatService chatService;
	private final ChatNotifier notifier;

	// ------------------------------------------------------------ khách hàng

	/** Client: SEND /app/customer/send {"content": "..."} */
	@MessageMapping("/customer/send")
	public void customerSend(@Payload SendMessageRequest request, Principal principal) {
		ChatPrincipal p = (ChatPrincipal) principal;
		chatService.sendCustomerMessage(p.conversationId(), request.content());
	}

	@MessageMapping("/customer/typing")
	public void customerTyping(@Payload boolean typing, Principal principal) {
		ChatPrincipal p = (ChatPrincipal) principal;
		notifier.typing(new TypingEvent(p.conversationId(), SenderType.CUSTOMER, p.displayName(), typing));
	}

	@MessageMapping("/customer/close")
	public void customerClose(Principal principal) {
		chatService.closeByCustomer(((ChatPrincipal) principal).conversationId());
	}

	// ------------------------------------------------------------ nhân viên

	@MessageMapping("/agent/conversations/{id}/claim")
	public void agentClaim(@DestinationVariable Long id, Principal principal) {
		chatService.claim(id, ((ChatPrincipal) principal).agentId());
	}

	/** Client: SEND /app/agent/conversations/{id}/send {"content": "..."} */
	@MessageMapping("/agent/conversations/{id}/send")
	public void agentSend(@DestinationVariable Long id, @Payload SendMessageRequest request, Principal principal) {
		chatService.sendAgentMessage(id, ((ChatPrincipal) principal).agentId(), request.content());
	}

	@MessageMapping("/agent/conversations/{id}/typing")
	public void agentTyping(@DestinationVariable Long id, @Payload boolean typing, Principal principal) {
		ChatPrincipal p = (ChatPrincipal) principal;
		notifier.typing(new TypingEvent(id, SenderType.AGENT, p.displayName(), typing));
	}

	@MessageMapping("/agent/conversations/{id}/close")
	public void agentClose(@DestinationVariable Long id, Principal principal) {
		chatService.closeByAgent(id, ((ChatPrincipal) principal).agentId());
	}

	// ------------------------------------------------------------ lỗi

	/** Lỗi nghiệp vụ chỉ gửi về đúng kết nối gây lỗi: /user/queue/errors. */
	@MessageExceptionHandler(ChatException.class)
	@SendToUser(destinations = Destinations.USER_ERRORS_QUEUE, broadcast = false)
	public ErrorMessage handleChatException(ChatException e) {
		return new ErrorMessage(e.getMessage());
	}

	@MessageExceptionHandler(ObjectOptimisticLockingFailureException.class)
	@SendToUser(destinations = Destinations.USER_ERRORS_QUEUE, broadcast = false)
	public ErrorMessage handleConcurrentUpdate() {
		return new ErrorMessage("Phiên chat vừa được cập nhật bởi người khác, vui lòng thử lại.");
	}
}
