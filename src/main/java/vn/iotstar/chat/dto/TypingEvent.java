package vn.iotstar.chat.dto;

import vn.iotstar.chat.entity.SenderType;

/** Sự kiện "đang nhập..." (không lưu DB). */
public record TypingEvent(Long conversationId, SenderType senderType, String senderName, boolean typing) {
}
