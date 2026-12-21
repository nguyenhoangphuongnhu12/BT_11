package vn.iotstar.chat.dto;

import java.time.LocalDateTime;

import vn.iotstar.chat.entity.Conversation;
import vn.iotstar.chat.entity.ConversationStatus;

/** Thông tin tóm tắt một phiên chat, hiển thị ở danh sách của nhân viên. */
public record ConversationDto(Long id, String customerName, String customerEmail, ConversationStatus status,
		Long agentId, String agentName, String lastMessage, LocalDateTime updatedAt) {

	public static ConversationDto from(Conversation c, String lastMessage) {
		Long agentId = c.getAgent() == null ? null : c.getAgent().getId();
		String agentName = c.getAgent() == null ? null : c.getAgent().getFullName();
		return new ConversationDto(c.getId(), c.getCustomerName(), c.getCustomerEmail(), c.getStatus(), agentId,
				agentName, lastMessage, c.getUpdatedAt());
	}
}
