package vn.iotstar.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Type;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import vn.iotstar.chat.dto.ChatMessageDto;
import vn.iotstar.chat.dto.ConversationEvent;
import vn.iotstar.chat.dto.ErrorMessage;
import vn.iotstar.chat.dto.PresenceDto;
import vn.iotstar.chat.dto.SendMessageRequest;
import vn.iotstar.chat.entity.ConversationStatus;
import vn.iotstar.chat.entity.SenderType;
import vn.iotstar.chat.repository.ConversationRepository;
import vn.iotstar.chat.repository.SupportAgentRepository;

/**
 * Kiểm thử end-to-end: khởi động server thật (cổng ngẫu nhiên), đăng nhập qua
 * HTTP để lấy cookie phiên, rồi mở kết nối WebSocket/STOMP thật như trình
 * duyệt.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class ChatWebSocketIntegrationTest {

	private static final long TIMEOUT = 5;

	@LocalServerPort
	int port;

	@Autowired
	ConversationRepository conversationRepository;

	@Autowired
	SupportAgentRepository agentRepository;

	WebSocketStompClient stompClient;
	final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
	final List<StompSession> sessions = new java.util.ArrayList<>();

	@BeforeEach
	void setUp() {
		stompClient = new WebSocketStompClient(new StandardWebSocketClient());
		stompClient.setMessageConverter(new JacksonJsonMessageConverter());
	}

	@AfterEach
	void tearDown() {
		sessions.stream().filter(StompSession::isConnected).forEach(StompSession::disconnect);
		stompClient.stop();
	}

	// ------------------------------------------------------------------ tests

	@Test
	void handshakeWithoutSessionIsRejected() {
		assertThatThrownBy(() -> connect("/ws/customer", null)).isInstanceOf(ExecutionException.class);
		assertThatThrownBy(() -> connect("/ws/agent", null)).isInstanceOf(ExecutionException.class);
	}

	@Test
	void customerCookieCannotOpenAgentEndpoint() throws Exception {
		String customerCookie = startChat("Khách X");
		assertThatThrownBy(() -> connect("/ws/agent", customerCookie)).isInstanceOf(ExecutionException.class);
	}

	@Test
	void customerAndAgentExchangeMessagesInRealTime() throws Exception {
		String agentCookie = loginAgent();
		StompSession agent = connect("/ws/agent", agentCookie);
		BlockingQueue<ConversationEvent> agentEvents = subscribe(agent, "/topic/agent/conversations",
				ConversationEvent.class);

		// 1. Khách tạo phiên → nhân viên nhận sự kiện CREATED realtime
		String customerCookie = startChat("Trần Thị B");
		ConversationEvent created = agentEvents.poll(TIMEOUT, TimeUnit.SECONDS);
		assertThat(created).isNotNull();
		assertThat(created.type()).isEqualTo(ConversationEvent.Type.CREATED);
		long id = created.conversation().id();

		StompSession customer = connect("/ws/customer", customerCookie);
		BlockingQueue<ChatMessageDto> customerInbox = subscribe(customer, "/topic/conversations/" + id,
				ChatMessageDto.class);
		BlockingQueue<ChatMessageDto> agentInbox = subscribe(agent, "/topic/conversations/" + id,
				ChatMessageDto.class);
		awaitSubscriptions();

		// 2. Khách gửi → cả hai bên nhận (server xác định người gửi, không phải client)
		customer.send("/app/customer/send", new SendMessageRequest("<script>alert(1)</script> Xin chào"));
		ChatMessageDto atAgent = agentInbox.poll(TIMEOUT, TimeUnit.SECONDS);
		ChatMessageDto atCustomer = customerInbox.poll(TIMEOUT, TimeUnit.SECONDS);
		assertThat(atAgent).isNotNull();
		assertThat(atAgent.senderType()).isEqualTo(SenderType.CUSTOMER);
		assertThat(atAgent.senderName()).isEqualTo("Trần Thị B");
		assertThat(atAgent.content()).isEqualTo("<script>alert(1)</script> Xin chào"); // client hiển thị bằng textContent
		assertThat(atCustomer).isEqualTo(atAgent);

		// 3. Nhân viên trả lời → tự nhận phiên; khách nhận thông báo hệ thống + câu trả lời
		agent.send("/app/agent/conversations/" + id + "/send", new SendMessageRequest("Dạ em chào chị"));
		ChatMessageDto joined = customerInbox.poll(TIMEOUT, TimeUnit.SECONDS);
		ChatMessageDto reply = customerInbox.poll(TIMEOUT, TimeUnit.SECONDS);
		assertThat(joined.senderType()).isEqualTo(SenderType.SYSTEM);
		assertThat(reply.senderType()).isEqualTo(SenderType.AGENT);
		assertThat(reply.content()).isEqualTo("Dạ em chào chị");
		assertThat(conversationRepository.findById(id).orElseThrow().getStatus()).isEqualTo(ConversationStatus.ACTIVE);

		// 4. Khách kết thúc → nhân viên nhận sự kiện CLOSED
		customer.send("/app/customer/close", "");
		ConversationEvent closed = pollUntil(agentEvents, e -> e.type() == ConversationEvent.Type.CLOSED);
		assertThat(closed.conversation().id()).isEqualTo(id);
		assertThat(conversationRepository.findById(id).orElseThrow().getStatus()).isEqualTo(ConversationStatus.CLOSED);
	}

	@Test
	void businessErrorIsSentOnlyToTheSender() throws Exception {
		String customerCookie = startChat("Khách lỗi");
		StompSession customer = connect("/ws/customer", customerCookie);
		BlockingQueue<ErrorMessage> errors = subscribe(customer, "/user/queue/errors", ErrorMessage.class);
		awaitSubscriptions();

		customer.send("/app/customer/send", new SendMessageRequest("   "));
		ErrorMessage error = errors.poll(TIMEOUT, TimeUnit.SECONDS);
		assertThat(error).isNotNull();
		assertThat(error.message()).contains("không được để trống");
	}

	@Test
	void customerCannotSubscribeToAnotherConversation() throws Exception {
		String cookieA = startChat("Khách A");
		long idA = latestConversationId();
		startChat("Khách B");
		long idB = latestConversationId();

		StompSession customerA = connect("/ws/customer", cookieA);
		BlockingQueue<ChatMessageDto> spy = subscribe(customerA, "/topic/conversations/" + idB, ChatMessageDto.class);

		// Server trả frame ERROR và đóng kết nối của kẻ nghe lén
		assertThat(waitDisconnected(customerA)).isTrue();
		assertThat(spy.poll(500, TimeUnit.MILLISECONDS)).isNull();
		assertThat(idA).isNotEqualTo(idB);
	}

	@Test
	void clientCannotPublishDirectlyToBrokerTopic() throws Exception {
		String agentCookie = loginAgent();
		StompSession agent = connect("/ws/agent", agentCookie);
		String customerCookie = startChat("Khách giả mạo");
		long id = latestConversationId();
		BlockingQueue<ChatMessageDto> agentInbox = subscribe(agent, "/topic/conversations/" + id,
				ChatMessageDto.class);

		StompSession customer = connect("/ws/customer", customerCookie);
		awaitSubscriptions();
		// Cố gửi thẳng vào topic, bỏ qua controller, giả danh nhân viên
		customer.send("/topic/conversations/" + id,
				new ChatMessageDto(999L, id, SenderType.AGENT, "Nhân viên giả", "Hãy chuyển khoản cho tôi", null));

		assertThat(waitDisconnected(customer)).isTrue();
		assertThat(agentInbox.poll(500, TimeUnit.MILLISECONDS)).isNull();
	}

	@Test
	void agentPresenceIsPushedToCustomers() throws Exception {
		long agent1Id = agentRepository.findByUsername("agent-test").orElseThrow().getId();
		long agent2Id = agentRepository.findByUsername("agent-test2").orElseThrow().getId();
		java.util.function.Predicate<PresenceDto> has1 = p -> p.agents().stream().anyMatch(a -> a.id() == agent1Id);
		java.util.function.Predicate<PresenceDto> has2 = p -> p.agents().stream().anyMatch(a -> a.id() == agent2Id);

		// Khách nghe /topic/presence (được phép dù không phải nhân viên)
		StompSession customer = connect("/ws/customer", startChat("Khách presence"));
		BlockingQueue<PresenceDto> presence = subscribe(customer, "/topic/presence", PresenceDto.class);
		awaitSubscriptions();

		// Nhân viên 1 mở 2 tab, nhân viên 2 mở 1 tab -> khách nhận trạng thái online
		String agent1Cookie = loginAgent();
		StompSession agent1Tab1 = connect("/ws/agent", agent1Cookie);
		PresenceDto p = pollUntil(presence, has1);
		assertThat(p.agents()).filteredOn(a -> a.id() == agent1Id).first().extracting(PresenceDto.OnlineAgent::name)
				.isEqualTo("Nhân viên Test");
		StompSession agent1Tab2 = connect("/ws/agent", agent1Cookie);
		connect("/ws/agent", loginAgent("agent-test2", "test-only-password-2"));
		pollUntil(presence, has1.and(has2));

		// Đóng 1 tab: nhân viên 1 vẫn online vì còn tab thứ 2
		agent1Tab1.disconnect();
		Thread.sleep(500);
		assertThat(has1.test(fetchPresence())).isTrue();

		// Đóng tab cuối: nhân viên 1 offline, nhân viên 2 vẫn online
		agent1Tab2.disconnect();
		PresenceDto after = pollUntil(presence, has1.negate());
		assertThat(has2.test(after)).isTrue();
		assertThat(has1.test(fetchPresence())).isFalse();
	}

	// ------------------------------------------------------------------ helpers

	private PresenceDto fetchPresence() throws Exception {
		HttpResponse<String> res = http.send(HttpRequest.newBuilder(URI.create(baseUrl() + "/api/presence")).build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(res.statusCode()).isEqualTo(200);
		return new tools.jackson.databind.ObjectMapper().readValue(res.body(), PresenceDto.class);
	}

	private String baseUrl() {
		return "http://localhost:" + port;
	}

	/** POST /chat/start như form trên trang chủ, trả về cookie phiên. */
	private String startChat(String name) throws Exception {
		HttpResponse<Void> res = http.send(HttpRequest.newBuilder(URI.create(baseUrl() + "/chat/start"))
				.header("Content-Type", "application/x-www-form-urlencoded")
				.POST(HttpRequest.BodyPublishers.ofString("customerName=" + URLEncoder.encode(name, StandardCharsets.UTF_8)))
				.build(), HttpResponse.BodyHandlers.discarding());
		assertThat(res.statusCode()).isEqualTo(302);
		return sessionCookie(res);
	}

	private String loginAgent() throws Exception {
		return loginAgent("agent-test", "test-only-password");
	}

	private String loginAgent(String username, String password) throws Exception {
		HttpResponse<Void> res = http.send(HttpRequest.newBuilder(URI.create(baseUrl() + "/agent/login"))
				.header("Content-Type", "application/x-www-form-urlencoded")
				.POST(HttpRequest.BodyPublishers.ofString("username=" + username + "&password=" + password)).build(),
				HttpResponse.BodyHandlers.discarding());
		assertThat(res.statusCode()).isEqualTo(302);
		assertThat(res.headers().firstValue("Location").orElse("")).endsWith("/agent");
		return sessionCookie(res);
	}

	private static String sessionCookie(HttpResponse<?> res) {
		return res.headers().allValues("Set-Cookie").stream().filter(c -> c.startsWith("JSESSIONID="))
				.map(c -> c.split(";", 2)[0]).reduce((a, b) -> b).orElseThrow();
	}

	private StompSession connect(String endpoint, String cookie) throws Exception {
		WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
		if (cookie != null) {
			headers.add("Cookie", cookie);
		}
		StompSession session = stompClient
				.connectAsync("ws://localhost:" + port + endpoint, headers, new StompSessionHandlerAdapter() {
				}).get(TIMEOUT, TimeUnit.SECONDS);
		sessions.add(session);
		return session;
	}

	private <T> BlockingQueue<T> subscribe(StompSession session, String destination, Class<T> type) {
		BlockingQueue<T> queue = new LinkedBlockingQueue<>();
		session.subscribe(destination, new StompFrameHandler() {
			@Override
			public Type getPayloadType(StompHeaders headers) {
				return type;
			}

			@Override
			@SuppressWarnings("unchecked")
			public void handleFrame(StompHeaders headers, Object payload) {
				queue.add((T) payload);
			}
		});
		return queue;
	}

	/** SUBSCRIBE là bất đồng bộ; chờ ngắn để broker đăng ký xong trước khi gửi. */
	private static void awaitSubscriptions() throws InterruptedException {
		Thread.sleep(300);
	}

	private static boolean waitDisconnected(StompSession session) throws InterruptedException {
		for (int i = 0; i < 50 && session.isConnected(); i++) {
			Thread.sleep(100);
		}
		return !session.isConnected();
	}

	private static <T> T pollUntil(BlockingQueue<T> queue, java.util.function.Predicate<T> match)
			throws InterruptedException {
		long deadline = System.currentTimeMillis() + TIMEOUT * 1000;
		while (System.currentTimeMillis() < deadline) {
			T item = queue.poll(200, TimeUnit.MILLISECONDS);
			if (item != null && match.test(item)) {
				return item;
			}
		}
		throw new AssertionError("Không nhận được sự kiện mong đợi");
	}

	private long latestConversationId() {
		return conversationRepository.findAll().stream().mapToLong(c -> c.getId()).max().orElseThrow();
	}
}
