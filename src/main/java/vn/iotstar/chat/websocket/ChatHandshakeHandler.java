package vn.iotstar.chat.websocket;

import java.security.Principal;
import java.util.Map;

import org.springframework.http.server.ServerHttpRequest;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.support.DefaultHandshakeHandler;

/**
 * Gắn {@link ChatPrincipal} (do {@link ChatHandshakeInterceptor} xác định) làm
 * "user" của kết nối WebSocket. Nhờ đó các @MessageMapping nhận được Principal
 * và server có thể gửi riêng cho từng kết nối qua /user/queue/...
 */
public class ChatHandshakeHandler extends DefaultHandshakeHandler {

	@Override
	protected Principal determineUser(ServerHttpRequest request, WebSocketHandler wsHandler,
			Map<String, Object> attributes) {
		return (Principal) attributes.get(ChatHandshakeInterceptor.PRINCIPAL_ATTR);
	}
}
