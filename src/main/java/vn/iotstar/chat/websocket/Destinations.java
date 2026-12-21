package vn.iotstar.chat.websocket;

/** Tập trung tên các destination STOMP để server và client dùng thống nhất. */
public final class Destinations {

	/** Prefix của các @MessageMapping (client SEND tới /app/...). */
	public static final String APP_PREFIX = "/app";

	/** Mỗi phiên chat có một topic riêng: /topic/conversations/{id}. */
	public static final String CONVERSATION_TOPIC_PREFIX = "/topic/conversations/";

	/** Topic chỉ dành cho nhân viên: danh sách phiên thay đổi. */
	public static final String AGENT_CONVERSATIONS_TOPIC = "/topic/agent/conversations";

	/** Trạng thái online/offline của nhân viên, mọi client đều được nghe. */
	public static final String PRESENCE_TOPIC = "/topic/presence";

	/** Queue riêng của từng người dùng để nhận lỗi: client subscribe /user/queue/errors. */
	public static final String USER_ERRORS_QUEUE = "/queue/errors";

	private Destinations() {
	}

	public static String conversation(Long id) {
		return CONVERSATION_TOPIC_PREFIX + id;
	}

	public static String conversationTyping(Long id) {
		return CONVERSATION_TOPIC_PREFIX + id + "/typing";
	}

	public static String conversationStatus(Long id) {
		return CONVERSATION_TOPIC_PREFIX + id + "/status";
	}

	/**
	 * Lấy id phiên từ destination dạng /topic/conversations/{id},
	 * /topic/conversations/{id}/typing hoặc /topic/conversations/{id}/status.
	 * Trả về null nếu destination không đúng dạng.
	 */
	public static Long parseConversationId(String destination) {
		if (destination == null || !destination.startsWith(CONVERSATION_TOPIC_PREFIX)) {
			return null;
		}
		String rest = destination.substring(CONVERSATION_TOPIC_PREFIX.length());
		for (String suffix : new String[] { "/typing", "/status" }) {
			if (rest.endsWith(suffix)) {
				rest = rest.substring(0, rest.length() - suffix.length());
				break;
			}
		}
		if (rest.isEmpty() || !rest.chars().allMatch(Character::isDigit) || rest.length() > 18) {
			return null;
		}
		return Long.valueOf(rest);
	}
}
