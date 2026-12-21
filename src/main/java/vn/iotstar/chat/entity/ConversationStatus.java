package vn.iotstar.chat.entity;

public enum ConversationStatus {
	/** Khách vừa tạo phiên, chưa có nhân viên nhận. */
	WAITING,
	/** Đã có nhân viên nhận và đang trao đổi. */
	ACTIVE,
	/** Đã kết thúc, không gửi thêm tin nhắn. */
	CLOSED
}
