package vn.iotstar.chat.dto;

/** Sự kiện thay đổi trạng thái phiên, phát cho tất cả nhân viên. */
public record ConversationEvent(Type type, ConversationDto conversation) {

	public enum Type {
		CREATED, UPDATED, CLOSED
	}
}
