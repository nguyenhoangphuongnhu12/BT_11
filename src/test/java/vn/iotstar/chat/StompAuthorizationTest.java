package vn.iotstar.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import vn.iotstar.chat.websocket.ChatPrincipal;
import vn.iotstar.chat.websocket.Destinations;
import vn.iotstar.chat.websocket.StompAuthorizationInterceptor;

/** Unit test cho quy tắc phân quyền SUBSCRIBE / SEND ở tầng STOMP. */
class StompAuthorizationTest {

	private final StompAuthorizationInterceptor interceptor = new StompAuthorizationInterceptor();
	private final ChatPrincipal customer5 = new ChatPrincipal("c5", ChatPrincipal.Role.CUSTOMER, "Khách", null, 5L);
	private final ChatPrincipal agent = new ChatPrincipal("a1", ChatPrincipal.Role.AGENT, "NV", 1L, null);

	private Message<byte[]> frame(StompCommand command, String destination, ChatPrincipal user) {
		StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
		accessor.setDestination(destination);
		accessor.setUser(user);
		accessor.setLeaveMutable(true);
		return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
	}

	private void allowed(StompCommand cmd, String dest, ChatPrincipal user) {
		assertThatCode(() -> interceptor.preSend(frame(cmd, dest, user), null)).doesNotThrowAnyException();
	}

	private void denied(StompCommand cmd, String dest, ChatPrincipal user) {
		assertThatThrownBy(() -> interceptor.preSend(frame(cmd, dest, user), null))
				.isInstanceOf(MessageDeliveryException.class);
	}

	@Test
	void customerCanOnlySubscribeOwnConversation() {
		allowed(StompCommand.SUBSCRIBE, "/topic/conversations/5", customer5);
		allowed(StompCommand.SUBSCRIBE, "/topic/conversations/5/typing", customer5);
		allowed(StompCommand.SUBSCRIBE, "/topic/conversations/5/status", customer5);
		allowed(StompCommand.SUBSCRIBE, "/user/queue/errors", customer5);
		allowed(StompCommand.SUBSCRIBE, "/topic/presence", customer5);
		denied(StompCommand.SUBSCRIBE, "/topic/conversations/6", customer5);
		denied(StompCommand.SUBSCRIBE, "/topic/conversations/50", customer5);
		denied(StompCommand.SUBSCRIBE, "/topic/agent/conversations", customer5);
		denied(StompCommand.SUBSCRIBE, "/topic/conversations/*", customer5);
	}

	@Test
	void agentCanSubscribeAnyConversationAndAgentTopic() {
		allowed(StompCommand.SUBSCRIBE, "/topic/conversations/6", agent);
		allowed(StompCommand.SUBSCRIBE, "/topic/agent/conversations", agent);
		allowed(StompCommand.SUBSCRIBE, "/topic/presence", agent);
		denied(StompCommand.SUBSCRIBE, "/topic/other", agent);
	}

	@Test
	void sendIsRestrictedByRoleAndNeverDirectlyToBroker() {
		allowed(StompCommand.SEND, "/app/customer/send", customer5);
		denied(StompCommand.SEND, "/app/agent/conversations/5/send", customer5);
		denied(StompCommand.SEND, "/topic/conversations/5", customer5);
		allowed(StompCommand.SEND, "/app/agent/conversations/5/send", agent);
		denied(StompCommand.SEND, "/app/customer/send", agent);
		denied(StompCommand.SEND, "/topic/agent/conversations", agent);
		denied(StompCommand.SEND, "/topic/presence", agent); // không ai được tự phát trạng thái online
	}

	@Test
	void unauthenticatedFrameIsDenied() {
		denied(StompCommand.SUBSCRIBE, "/topic/conversations/5", null);
	}

	@Test
	void parseConversationId() {
		assertThat(Destinations.parseConversationId("/topic/conversations/12")).isEqualTo(12L);
		assertThat(Destinations.parseConversationId("/topic/conversations/12/typing")).isEqualTo(12L);
		assertThat(Destinations.parseConversationId("/topic/conversations/abc")).isNull();
		assertThat(Destinations.parseConversationId("/topic/conversations/")).isNull();
		assertThat(Destinations.parseConversationId("/topic/conversations/1/2")).isNull();
		assertThat(Destinations.parseConversationId("/queue/x")).isNull();
	}
}
