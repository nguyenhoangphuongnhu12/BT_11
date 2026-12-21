package vn.iotstar.chat.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Một tin nhắn trong phiên hỗ trợ (được lưu để xem lại lịch sử). */
@Entity
@Table(name = "chat_messages", indexes = @Index(name = "ix_chat_messages_conversation", columnList = "conversation_id, sent_at"))
@Getter
@Setter
@NoArgsConstructor
public class ChatMessage {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "message_id")
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "conversation_id", nullable = false)
	private Conversation conversation;

	@Enumerated(EnumType.STRING)
	@Column(name = "sender_type", nullable = false, length = 20)
	private SenderType senderType;

	@Column(name = "sender_name", nullable = false, length = 100)
	private String senderName;

	@Column(nullable = false, length = 1000)
	private String content;

	@Column(name = "sent_at", nullable = false)
	private LocalDateTime sentAt;

	@PrePersist
	void onCreate() {
		if (sentAt == null) {
			sentAt = LocalDateTime.now();
		}
	}
}
