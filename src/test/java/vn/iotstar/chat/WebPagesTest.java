package vn.iotstar.chat;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import vn.iotstar.chat.config.SessionKeys;
import vn.iotstar.chat.dto.ConversationDto;
import vn.iotstar.chat.entity.ConversationStatus;
import vn.iotstar.chat.service.ChatService;

/** Kiểm thử các trang HTTP (Thymeleaf) và phân quyền trang nhân viên. */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class WebPagesTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	ChatService chatService;

	@Test
	void homePageRenders() throws Exception {
		mvc.perform(get("/")).andExpect(status().isOk()).andExpect(content().string(containsString("Bắt đầu trò chuyện")));
	}

	@Test
	void startChatValidatesName() throws Exception {
		mvc.perform(post("/chat/start").param("customerName", " ").param("customerEmail", "sai-email"))
				.andExpect(status().isOk())
				.andExpect(model().attributeHasFieldErrors("form", "customerName", "customerEmail"));
	}

	@Test
	void startChatStoresConversationInSessionAndRendersChat() throws Exception {
		MockHttpSession session = new MockHttpSession();
		mvc.perform(post("/chat/start").session(session).param("customerName", "Lê Văn C"))
				.andExpect(redirectedUrl("/chat"))
				.andExpect(request().sessionAttribute(SessionKeys.CUSTOMER_CONVERSATION_ID,
						org.hamcrest.Matchers.notNullValue()));
		mvc.perform(get("/chat").session(session)).andExpect(status().isOk())
				.andExpect(content().string(containsString("Xin chào Lê Văn C")));
		mvc.perform(get("/chat/messages").session(session)).andExpect(status().isOk())
				.andExpect(content().string(containsString("\"senderType\":\"SYSTEM\"")));
	}

	@Test
	void newChatAfterCloseKeepsCustomerInfo() throws Exception {
		MockHttpSession session = new MockHttpSession();
		mvc.perform(post("/chat/start").session(session).param("customerName", "Phạm Thị D")
				.param("customerEmail", "d@example.com")).andExpect(redirectedUrl("/chat"));
		Long first = (Long) session.getAttribute(SessionKeys.CUSTOMER_CONVERSATION_ID);

		// phiên còn mở: không tạo phiên mới
		mvc.perform(post("/chat/new").session(session)).andExpect(redirectedUrl("/chat"));
		org.junit.jupiter.api.Assertions.assertEquals(first, session.getAttribute(SessionKeys.CUSTOMER_CONVERSATION_ID));

		chatService.closeByCustomer(first);
		mvc.perform(post("/chat/new").session(session)).andExpect(redirectedUrl("/chat"));
		Long second = (Long) session.getAttribute(SessionKeys.CUSTOMER_CONVERSATION_ID);
		org.junit.jupiter.api.Assertions.assertNotEquals(first, second);
		ConversationDto c = chatService.getConversation(second);
		org.junit.jupiter.api.Assertions.assertEquals("Phạm Thị D", c.customerName());
		org.junit.jupiter.api.Assertions.assertEquals("d@example.com", c.customerEmail());
		org.junit.jupiter.api.Assertions.assertEquals(ConversationStatus.WAITING, c.status());
	}

	@Test
	void closedConversationsApiRequiresAgent() throws Exception {
		mvc.perform(get("/agent/api/conversations/closed")).andExpect(status().isUnauthorized());

		ConversationDto c = chatService.startConversation("Võ Văn E", null);
		chatService.closeByCustomer(c.id());
		MockHttpSession session = new MockHttpSession();
		mvc.perform(post("/agent/login").session(session).param("username", "agent-test")
				.param("password", "test-only-password")).andExpect(redirectedUrl("/agent"));
		mvc.perform(get("/agent/api/conversations/closed").session(session)).andExpect(status().isOk())
				.andExpect(content().string(containsString("Võ Văn E")))
				.andExpect(content().string(containsString("\"status\":\"CLOSED\"")));
	}

	@Test
	void chatPageWithoutConversationRedirectsHome() throws Exception {
		mvc.perform(get("/chat")).andExpect(redirectedUrl("/"));
		mvc.perform(get("/chat/messages")).andExpect(status().isUnauthorized());
	}

	@Test
	void agentPagesRequireLogin() throws Exception {
		mvc.perform(get("/agent")).andExpect(redirectedUrl("/agent/login"));
		mvc.perform(get("/agent/api/conversations")).andExpect(status().isUnauthorized());
	}

	@Test
	void agentLogin() throws Exception {
		mvc.perform(post("/agent/login").param("username", "agent-test").param("password", "sai"))
				.andExpect(status().isOk()).andExpect(content().string(containsString("Sai tên đăng nhập")));

		MockHttpSession session = new MockHttpSession();
		mvc.perform(post("/agent/login").session(session).param("username", "agent-test")
				.param("password", "test-only-password")).andExpect(redirectedUrl("/agent"));
		mvc.perform(get("/agent").session(session)).andExpect(status().isOk())
				.andExpect(content().string(containsString("Nhân viên Test")));
	}
}
