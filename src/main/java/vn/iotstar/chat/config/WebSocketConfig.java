package vn.iotstar.chat.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

import lombok.RequiredArgsConstructor;
import vn.iotstar.chat.websocket.ChatHandshakeHandler;
import vn.iotstar.chat.websocket.ChatHandshakeInterceptor;
import vn.iotstar.chat.websocket.Destinations;
import vn.iotstar.chat.websocket.StompAuthorizationInterceptor;

/**
 * Cấu hình WebSocket: STOMP over WebSocket cho chức năng chat, endpoint
 * /ws/customer và /ws/agent, prefix /app cho message gửi tới controller,
 * simple broker cho /topic và /queue.
 * Chỉ các origin trong {@code app.chat.allowed-origins} mới mở được kết nối
 * (không dùng "*").
 */
@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

	private final ChatProperties properties;

	@Override
	public void registerStompEndpoints(StompEndpointRegistry registry) {
		registry.addEndpoint(ChatHandshakeInterceptor.CUSTOMER_ENDPOINT, ChatHandshakeInterceptor.AGENT_ENDPOINT)
				.setAllowedOriginPatterns(allowedOrigins())
				.addInterceptors(new ChatHandshakeInterceptor())
				.setHandshakeHandler(new ChatHandshakeHandler());
	}

	@Override
	public void configureMessageBroker(MessageBrokerRegistry registry) {
		ThreadPoolTaskScheduler heartbeatScheduler = new ThreadPoolTaskScheduler();
		heartbeatScheduler.setPoolSize(1);
		heartbeatScheduler.setThreadNamePrefix("ws-heartbeat-");
		heartbeatScheduler.initialize();

		registry.setApplicationDestinationPrefixes(Destinations.APP_PREFIX);
		registry.setUserDestinationPrefix("/user");
		// Simple broker trong bộ nhớ; heartbeat 10s để phát hiện kết nối chết
		registry.enableSimpleBroker("/topic", "/queue")
				.setHeartbeatValue(new long[] { 10_000, 10_000 })
				.setTaskScheduler(heartbeatScheduler);
	}

	@Override
	public void configureClientInboundChannel(ChannelRegistration registration) {
		registration.interceptors(new StompAuthorizationInterceptor());
	}

	@Override
	public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
		registration.setMessageSizeLimit(16 * 1024) // một frame STOMP tối đa 16KB
				.setSendBufferSizeLimit(512 * 1024)
				.setSendTimeLimit(15_000);
	}


	private String[] allowedOrigins() {
		return properties.allowedOrigins().stream().map(String::strip).filter(s -> !s.isEmpty() && !s.equals("*"))
				.toArray(String[]::new);
	}
}
