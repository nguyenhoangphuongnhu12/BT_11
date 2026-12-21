package vn.iotstar.chat.websocket;

import java.security.Principal;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import vn.iotstar.chat.dto.PresenceDto;

/**
 * Theo dõi nhân viên online/offline dựa trên vòng đời kết nối WebSocket.
 * <ul>
 * <li>{@link SessionConnectedEvent}: một kết nối STOMP vừa mở (sau CONNECT).</li>
 * <li>{@link SessionDisconnectEvent}: kết nối đóng (đóng tab, mất mạng, hết
 * heartbeat...).</li>
 * </ul>
 * Một nhân viên có thể mở nhiều tab nên lưu tập session id của từng người:
 * chỉ khi tab cuối cùng đóng mới coi là offline. Mỗi khi danh sách online
 * thay đổi, server chủ động đẩy trạng thái mới tới {@code /topic/presence}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PresenceTracker {

	private final SimpMessagingTemplate messagingTemplate;

	/** agentId -> (tên hiển thị, các session WebSocket đang mở). */
	private final Map<Long, AgentSessions> online = new ConcurrentHashMap<>();

	private record AgentSessions(String name, Set<String> sessionIds) {
	}

	@EventListener
	public void onConnected(SessionConnectedEvent event) {
		if (!(event.getUser() instanceof ChatPrincipal p) || !p.isAgent()) {
			return;
		}
		String sessionId = StompHeaderAccessor.wrap(event.getMessage()).getSessionId();
		boolean[] cameOnline = { false };
		online.compute(p.agentId(), (id, current) -> {
			if (current == null) {
				cameOnline[0] = true;
				current = new AgentSessions(p.displayName(), ConcurrentHashMap.newKeySet());
			}
			current.sessionIds().add(sessionId);
			return current;
		});
		if (cameOnline[0]) {
			log.debug("Nhân viên #{} online", p.agentId());
			broadcast();
		}
	}

	@EventListener
	public void onDisconnected(SessionDisconnectEvent event) {
		Principal user = event.getUser();
		if (!(user instanceof ChatPrincipal p) || !p.isAgent()) {
			return;
		}
		boolean[] wentOffline = { false };
		online.computeIfPresent(p.agentId(), (id, current) -> {
			current.sessionIds().remove(event.getSessionId());
			if (current.sessionIds().isEmpty()) {
				wentOffline[0] = true;
				return null; // xóa khỏi map
			}
			return current;
		});
		if (wentOffline[0]) {
			log.debug("Nhân viên #{} offline", p.agentId());
			broadcast();
		}
	}

	/** Trạng thái hiện tại (cho client vừa kết nối hoặc kết nối lại). */
	public PresenceDto snapshot() {
		var agents = online.entrySet().stream()
				.map(e -> new PresenceDto.OnlineAgent(e.getKey(), e.getValue().name()))
				.sorted(Comparator.comparing(PresenceDto.OnlineAgent::id)).toList();
		return new PresenceDto(agents.size(), agents);
	}

	private void broadcast() {
		messagingTemplate.convertAndSend(Destinations.PRESENCE_TOPIC, snapshot());
	}
}
