package vn.iotstar.chat.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import vn.iotstar.chat.config.ChatProperties;
import vn.iotstar.chat.config.SessionKeys;
import vn.iotstar.chat.dto.ChatMessageDto;
import vn.iotstar.chat.dto.ConversationDto;
import vn.iotstar.chat.dto.StartChatForm;
import vn.iotstar.chat.entity.ConversationStatus;
import vn.iotstar.chat.exception.ChatException;
import vn.iotstar.chat.service.ChatService;
import vn.iotstar.chat.websocket.PresenceTracker;

/** Các trang HTTP phía khách hàng. Việc nhắn tin diễn ra qua WebSocket. */
@Controller
@RequestMapping("/chat")
@RequiredArgsConstructor
public class CustomerChatController {

	private final ChatService chatService;
	private final ChatProperties properties;
	private final PresenceTracker presenceTracker;

	@PostMapping("/start")
	public String start(@Valid @ModelAttribute("form") StartChatForm form, BindingResult result, Model model,
			HttpSession session) {
		if (result.hasErrors()) {
			model.addAttribute("hasConversation", false);
			model.addAttribute("onlineAgents", presenceTracker.snapshot().onlineCount());
			return "index";
		}
		ConversationDto c = chatService.startConversation(form.getCustomerName(), form.getCustomerEmail());
		session.setAttribute(SessionKeys.CUSTOMER_CONVERSATION_ID, c.id());
		session.setAttribute(SessionKeys.CUSTOMER_NAME, c.customerName());
		return "redirect:/chat";
	}

	@GetMapping
	public String chat(Model model, HttpSession session) {
		Long conversationId = (Long) session.getAttribute(SessionKeys.CUSTOMER_CONVERSATION_ID);
		if (conversationId == null) {
			return "redirect:/";
		}
		try {
			model.addAttribute("conversation", chatService.getConversation(conversationId));
			model.addAttribute("messages", chatService.getMessages(conversationId));
		} catch (ChatException e) { // phiên đã bị xóa khỏi DB
			clear(session);
			return "redirect:/";
		}
		model.addAttribute("maxLength", properties.maxMessageLength());
		return "customer/chat";
	}

	/** Lịch sử tin nhắn (JSON), dùng để đồng bộ lại khi WebSocket kết nối lại. */
	@GetMapping("/messages")
	@ResponseBody
	public ResponseEntity<List<ChatMessageDto>> messages(HttpSession session) {
		Long conversationId = (Long) session.getAttribute(SessionKeys.CUSTOMER_CONVERSATION_ID);
		if (conversationId == null) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
		}
		return ResponseEntity.ok(chatService.getMessages(conversationId));
	}

	@GetMapping("/status")
	@ResponseBody
	public ResponseEntity<ConversationDto> status(HttpSession session) {
		Long conversationId = (Long) session.getAttribute(SessionKeys.CUSTOMER_CONVERSATION_ID);
		if (conversationId == null) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
		}
		return ResponseEntity.ok(chatService.getConversation(conversationId));
	}

	/**
	 * Mở ngay một phiên mới với tên/email của phiên vừa kết thúc, khách không
	 * phải nhập lại thông tin. Phiên cũ còn mở thì giữ nguyên (không tạo trùng).
	 */
	@PostMapping("/new")
	public String newChat(HttpSession session) {
		Long conversationId = (Long) session.getAttribute(SessionKeys.CUSTOMER_CONVERSATION_ID);
		if (conversationId == null) {
			return "redirect:/";
		}
		ConversationDto old;
		try {
			old = chatService.getConversation(conversationId);
		} catch (ChatException e) { // phiên cũ không còn trong DB
			clear(session);
			return "redirect:/";
		}
		if (old.status() != ConversationStatus.CLOSED) {
			return "redirect:/chat";
		}
		ConversationDto c = chatService.startConversation(old.customerName(), old.customerEmail());
		session.setAttribute(SessionKeys.CUSTOMER_CONVERSATION_ID, c.id());
		session.setAttribute(SessionKeys.CUSTOMER_NAME, c.customerName());
		return "redirect:/chat";
	}

	private static void clear(HttpSession session) {
		session.removeAttribute(SessionKeys.CUSTOMER_CONVERSATION_ID);
		session.removeAttribute(SessionKeys.CUSTOMER_NAME);
	}
}
