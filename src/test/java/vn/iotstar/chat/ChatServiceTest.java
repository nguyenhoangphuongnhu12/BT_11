package vn.iotstar.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import vn.iotstar.chat.dto.ChatMessageDto;
import vn.iotstar.chat.dto.ConversationDto;
import vn.iotstar.chat.entity.ConversationStatus;
import vn.iotstar.chat.entity.SenderType;
import vn.iotstar.chat.entity.SupportAgent;
import vn.iotstar.chat.exception.ChatException;
import vn.iotstar.chat.repository.SupportAgentRepository;
import vn.iotstar.chat.service.AgentService;
import vn.iotstar.chat.service.ChatService;

/** Kiểm thử nghiệp vụ chat với DB H2. */
@ActiveProfiles("test")
@SpringBootTest
class ChatServiceTest {

	@Autowired
	ChatService chatService;
	@Autowired
	AgentService agentService;
	@Autowired
	SupportAgentRepository agentRepository;

	SupportAgent agent1;
	SupportAgent agent2;

	@BeforeEach
	void setUp() {
		agent1 = agentRepository.findByUsername("agent-test").orElseThrow();
		agent2 = agentRepository.findByUsername("agent-2")
				.orElseGet(() -> agentService.create("agent-2", "another-test-password", "Nhân viên 2"));
	}

	@Test
	void fullConversationFlow() {
		ConversationDto c = chatService.startConversation("  Nguyễn Văn A ", "a@example.com");
		assertThat(c.status()).isEqualTo(ConversationStatus.WAITING);
		assertThat(c.customerName()).isEqualTo("Nguyễn Văn A");

		chatService.sendCustomerMessage(c.id(), "  Đơn hàng của tôi chưa giao  ");
		ChatMessageDto reply = chatService.sendAgentMessage(c.id(), agent1.getId(), "Dạ, em kiểm tra ngay ạ");
		assertThat(reply.senderType()).isEqualTo(SenderType.AGENT);
		assertThat(reply.senderName()).isEqualTo("Nhân viên Test");

		ConversationDto active = chatService.getConversation(c.id());
		assertThat(active.status()).isEqualTo(ConversationStatus.ACTIVE);
		assertThat(active.agentId()).isEqualTo(agent1.getId());

		chatService.closeByAgent(c.id(), agent1.getId());
		assertThat(chatService.getConversation(c.id()).status()).isEqualTo(ConversationStatus.CLOSED);

		List<ChatMessageDto> messages = chatService.getMessages(c.id());
		assertThat(messages).extracting(ChatMessageDto::senderType).containsExactly(SenderType.SYSTEM,
				SenderType.CUSTOMER, SenderType.SYSTEM, SenderType.AGENT, SenderType.SYSTEM);
		assertThat(messages.get(1).content()).isEqualTo("Đơn hàng của tôi chưa giao");
	}

	@Test
	void closedConversationRejectsMessages() {
		ConversationDto c = chatService.startConversation("B", null);
		chatService.closeByCustomer(c.id());
		assertThatThrownBy(() -> chatService.sendCustomerMessage(c.id(), "xin chào"))
				.isInstanceOf(ChatException.class).hasMessageContaining("đã kết thúc");
		assertThatThrownBy(() -> chatService.sendAgentMessage(c.id(), agent1.getId(), "xin chào"))
				.isInstanceOf(ChatException.class);
	}

	@Test
	void anotherAgentCannotTakeOverActiveConversation() {
		ConversationDto c = chatService.startConversation("C", null);
		chatService.claim(c.id(), agent1.getId());
		assertThatThrownBy(() -> chatService.sendAgentMessage(c.id(), agent2.getId(), "để tôi"))
				.isInstanceOf(ChatException.class).hasMessageContaining("đang do");
		assertThatThrownBy(() -> chatService.closeByAgent(c.id(), agent2.getId())).isInstanceOf(ChatException.class);
	}

	@Test
	void messageValidation() {
		ConversationDto c = chatService.startConversation("D", null);
		assertThatThrownBy(() -> chatService.sendCustomerMessage(c.id(), "   ")).isInstanceOf(ChatException.class);
		assertThatThrownBy(() -> chatService.sendCustomerMessage(c.id(), null)).isInstanceOf(ChatException.class);
		assertThatThrownBy(() -> chatService.sendCustomerMessage(c.id(), "x".repeat(1001)))
				.isInstanceOf(ChatException.class).hasMessageContaining("1000");
		assertThat(chatService.sendCustomerMessage(c.id(), "x".repeat(1000)).content()).hasSize(1000);
	}

	@Test
	void openListExcludesClosed() {
		ConversationDto open = chatService.startConversation("E", null);
		ConversationDto closed = chatService.startConversation("F", null);
		chatService.closeByCustomer(closed.id());
		assertThat(chatService.listOpenConversations()).extracting(ConversationDto::id).contains(open.id())
				.doesNotContain(closed.id());
	}

	@Test
	void closedListContainsOnlyClosedNewestFirst() {
		ConversationDto open = chatService.startConversation("G", null);
		ConversationDto first = chatService.startConversation("H", null);
		ConversationDto second = chatService.startConversation("I", null);
		chatService.closeByCustomer(first.id());
		chatService.closeByCustomer(second.id());
		List<ConversationDto> closed = chatService.listClosedConversations();
		assertThat(closed).extracting(ConversationDto::id).doesNotContain(open.id());
		assertThat(closed).allMatch(c -> c.status() == ConversationStatus.CLOSED);
		List<Long> ids = closed.stream().map(ConversationDto::id).toList();
		assertThat(ids.indexOf(second.id())).isLessThan(ids.indexOf(first.id()));
		assertThat(closed.get(ids.indexOf(second.id())).lastMessage()).contains("kết thúc");
	}

	@Test
	void agentAuthentication() {
		assertThat(agentService.authenticate("agent-test", "test-only-password")).isPresent();
		assertThat(agentService.authenticate("agent-test", "wrong")).isEmpty();
		assertThat(agentService.authenticate("nobody", "test-only-password")).isEmpty();
		assertThat(agent1.getPasswordHash()).startsWith("$2").doesNotContain("test-only-password");
	}
}
