package vn.iotstar.chat.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import vn.iotstar.chat.config.SessionKeys;
import vn.iotstar.chat.dto.StartChatForm;
import vn.iotstar.chat.websocket.PresenceTracker;

@Controller
@RequiredArgsConstructor
public class HomeController {

	private final PresenceTracker presenceTracker;

	@GetMapping("/")
	public String home(Model model, HttpSession session) {
		model.addAttribute("form", new StartChatForm());
		model.addAttribute("hasConversation", session.getAttribute(SessionKeys.CUSTOMER_CONVERSATION_ID) != null);
		model.addAttribute("onlineAgents", presenceTracker.snapshot().onlineCount());
		return "index";
	}
}
