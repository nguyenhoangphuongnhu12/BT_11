package vn.iotstar.chat.dto;

import java.util.List;

/**
 * Trạng thái trực tuyến của nhân viên, phát tới mọi client qua /topic/presence.
 *
 * @param onlineCount số nhân viên đang có ít nhất một kết nối WebSocket
 * @param agents      danh sách nhân viên đang online
 */
public record PresenceDto(int onlineCount, List<OnlineAgent> agents) {

	public record OnlineAgent(Long id, String name) {
	}
}
