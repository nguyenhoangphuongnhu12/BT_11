package vn.iotstar.chat.controller;

import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import vn.iotstar.chat.config.ChatProperties;
import vn.iotstar.chat.config.SessionKeys;
import vn.iotstar.chat.dto.ChatMessageDto;
import vn.iotstar.chat.dto.ConversationDto;
import vn.iotstar.chat.dto.ErrorMessage;
import vn.iotstar.chat.entity.SupportAgent;
import vn.iotstar.chat.exception.ChatException;
import vn.iotstar.chat.service.AgentService;
import vn.iotstar.chat.service.ChatService;

/**
 * Trang của nhân viên hỗ trợ. Các URL /agent/** (trừ /agent/login) được bảo
 * vệ bởi interceptor trong {@code WebMvcConfig}.
 */
@Controller
@RequestMapping("/agent")
@RequiredArgsConstructor
public class AgentController {

	private final AgentService agentService;
	private final ChatService chatService;
	private final ChatProperties properties;

	@GetMapping("/login")
	public String loginForm() {
		return "agent/login";
	}

	@PostMapping("/login")
	public String login(@RequestParam String username, @RequestParam String password, HttpServletRequest request,
			Model model) {
		Optional<SupportAgent> agent = agentService.authenticate(username, password);
		if (agent.isEmpty()) {
			model.addAttribute("error", "Sai tên đăng nhập hoặc mật khẩu");
			model.addAttribute("username", username);
			return "agent/login";
		}
		HttpSession session = request.getSession();
		request.changeSessionId(); // chống tấn công cố định phiên (session fixation)
		session.setAttribute(SessionKeys.AGENT_ID, agent.get().getId());
		session.setAttribute(SessionKeys.AGENT_NAME, agent.get().getFullName());
		return "redirect:/agent";
	}

	@PostMapping("/logout")
	public String logout(HttpSession session) {
		session.removeAttribute(SessionKeys.AGENT_ID);
		session.removeAttribute(SessionKeys.AGENT_NAME);
		return "redirect:/agent/login";
	}

	@GetMapping
	public String dashboard(Model model, HttpSession session) {
		model.addAttribute("agentId", session.getAttribute(SessionKeys.AGENT_ID));
		model.addAttribute("agentName", session.getAttribute(SessionKeys.AGENT_NAME));
		model.addAttribute("conversations", chatService.listOpenConversations());
		model.addAttribute("maxLength", properties.maxMessageLength());
		return "agent/dashboard";
	}

	@GetMapping("/api/conversations")
	@ResponseBody
	public List<ConversationDto> conversations() {
		return chatService.listOpenConversations();
	}

	@GetMapping("/api/conversations/closed")
	@ResponseBody
	public List<ConversationDto> closedConversations() {
		return chatService.listClosedConversations();
	}

	@GetMapping("/api/conversations/{id}")
	@ResponseBody
	public ConversationDto conversation(@PathVariable Long id) {
		return chatService.getConversation(id);
	}

	@GetMapping("/api/conversations/{id}/messages")
	@ResponseBody
	public List<ChatMessageDto> messages(@PathVariable Long id) {
		return chatService.getMessages(id);
	}

	@ExceptionHandler(ChatException.class)
	@ResponseBody
	public ResponseEntity<ErrorMessage> notFound(ChatException e) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ErrorMessage(e.getMessage()));
	}
}
