package vn.iotstar.chat.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import vn.iotstar.chat.dto.PresenceDto;
import vn.iotstar.chat.websocket.PresenceTracker;

/**
 * Trạng thái online của nhân viên tại thời điểm gọi. Client gọi một lần sau
 * khi kết nối WebSocket; các thay đổi sau đó nhận qua /topic/presence.
 */
@RestController
@RequiredArgsConstructor
public class PresenceController {

	private final PresenceTracker presenceTracker;

	@GetMapping("/api/presence")
	public PresenceDto presence() {
		return presenceTracker.snapshot();
	}
}
