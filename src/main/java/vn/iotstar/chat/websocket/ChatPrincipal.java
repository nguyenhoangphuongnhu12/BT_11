package vn.iotstar.chat.websocket;

import java.security.Principal;

/**
 * Danh tính của một kết nối WebSocket, được xác định một lần lúc handshake từ
 * HttpSession (xem {@link ChatHandshakeHandler}). Mọi quyết định phân quyền ở
 * tầng STOMP đều dựa vào đối tượng này chứ không dựa vào dữ liệu client gửi.
 *
 * @param name           tên duy nhất của kết nối (dùng cho /user/queue/...)
 * @param role           khách hàng hay nhân viên
 * @param displayName    tên hiển thị
 * @param agentId        id nhân viên (null nếu là khách)
 * @param conversationId id phiên chat của khách (null nếu là nhân viên)
 */
public record ChatPrincipal(String name, Role role, String displayName, Long agentId, Long conversationId)
		implements Principal {

	public enum Role {
		CUSTOMER, AGENT
	}

	@Override
	public String getName() {
		return name;
	}

	public boolean isAgent() {
		return role == Role.AGENT;
	}

	public boolean isCustomer() {
		return role == Role.CUSTOMER;
	}
}
