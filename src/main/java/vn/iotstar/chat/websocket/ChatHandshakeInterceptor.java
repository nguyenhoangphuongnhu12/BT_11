package vn.iotstar.chat.websocket;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import jakarta.servlet.http.HttpSession;
import vn.iotstar.chat.config.SessionKeys;

/**
 * Chạy ở bước HANDSHAKE (request HTTP "Upgrade: websocket"), trước khi kết nối
 * được nâng cấp. Đọc HttpSession (cookie JSESSIONID gửi kèm handshake) để biết
 * ai đang kết nối:
 * <ul>
 * <li>{@code /ws/customer}: phải có phiên chat của khách trong session</li>
 * <li>{@code /ws/agent}: phải là nhân viên đã đăng nhập</li>
 * </ul>
 * Không thỏa thì trả 403 và KHÔNG nâng cấp lên WebSocket.
 */
public class ChatHandshakeInterceptor implements HandshakeInterceptor {

	public static final String PRINCIPAL_ATTR = "chatPrincipal";
	public static final String CUSTOMER_ENDPOINT = "/ws/customer";
	public static final String AGENT_ENDPOINT = "/ws/agent";

	@Override
	public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler,
			Map<String, Object> attributes) {
		ChatPrincipal principal = resolvePrincipal(request);
		if (principal == null) {
			response.setStatusCode(HttpStatus.FORBIDDEN);
			return false;
		}
		attributes.put(PRINCIPAL_ATTR, principal);
		return true;
	}

	@Override
	public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler,
			Exception exception) {
		// không cần xử lý
	}

	private ChatPrincipal resolvePrincipal(ServerHttpRequest request) {
		if (!(request instanceof ServletServerHttpRequest servletRequest)) {
			return null;
		}
		HttpSession session = servletRequest.getServletRequest().getSession(false);
		if (session == null) {
			return null;
		}
		String path = servletRequest.getServletRequest().getRequestURI()
				.substring(servletRequest.getServletRequest().getContextPath().length());
		String connectionId = UUID.randomUUID().toString();

		if (path.startsWith(AGENT_ENDPOINT)
				&& session.getAttribute(SessionKeys.AGENT_ID) instanceof Long agentId) {
			String name = (String) session.getAttribute(SessionKeys.AGENT_NAME);
			return new ChatPrincipal("agent-" + agentId + "-" + connectionId, ChatPrincipal.Role.AGENT, name, agentId,
					null);
		}
		if (path.startsWith(CUSTOMER_ENDPOINT)
				&& session.getAttribute(SessionKeys.CUSTOMER_CONVERSATION_ID) instanceof Long conversationId) {
			String name = (String) session.getAttribute(SessionKeys.CUSTOMER_NAME);
			return new ChatPrincipal("customer-" + conversationId + "-" + connectionId, ChatPrincipal.Role.CUSTOMER,
					name, null, conversationId);
		}
		return null;
	}
}
