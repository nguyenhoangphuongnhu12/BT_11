package vn.iotstar.chat.service;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import vn.iotstar.chat.config.ChatProperties;
import vn.iotstar.chat.dto.ChatMessageDto;
import vn.iotstar.chat.dto.ConversationDto;
import vn.iotstar.chat.dto.ConversationEvent;
import vn.iotstar.chat.entity.ChatMessage;
import vn.iotstar.chat.entity.Conversation;
import vn.iotstar.chat.entity.ConversationStatus;
import vn.iotstar.chat.entity.SenderType;
import vn.iotstar.chat.entity.SupportAgent;
import vn.iotstar.chat.exception.ChatException;
import vn.iotstar.chat.repository.ChatMessageRepository;
import vn.iotstar.chat.repository.ConversationRepository;
import vn.iotstar.chat.repository.SupportAgentRepository;

/**
 * Nghiệp vụ chat hỗ trợ khách hàng. Service chỉ lưu DB và phát sự kiện; việc
 * đẩy xuống WebSocket do {@link ChatNotifier} thực hiện sau khi commit.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class ChatService {

	static final String SYSTEM_NAME = "Hệ thống";

	private final ConversationRepository conversationRepository;
	private final ChatMessageRepository messageRepository;
	private final SupportAgentRepository agentRepository;
	private final ApplicationEventPublisher events;
	private final ChatProperties properties;

	// ---------------------------------------------------------------- khách hàng

	public ConversationDto startConversation(String customerName, String customerEmail) {
		Conversation c = new Conversation();
		c.setCustomerName(customerName.strip());
		c.setCustomerEmail(customerEmail == null || customerEmail.isBlank() ? null : customerEmail.strip());
		c.setStatus(ConversationStatus.WAITING);
		conversationRepository.save(c);

		ChatMessage welcome = addMessage(c, SenderType.SYSTEM, SYSTEM_NAME,
				"Xin chào " + c.getCustomerName() + "! Yêu cầu của bạn đã được ghi nhận, nhân viên sẽ phản hồi trong giây lát.");
		ConversationDto dto = ConversationDto.from(c, welcome.getContent());
		events.publishEvent(new ConversationEvent(ConversationEvent.Type.CREATED, dto));
		return dto;
	}

	public ChatMessageDto sendCustomerMessage(Long conversationId, String rawContent) {
		Conversation c = findOpen(conversationId);
		ChatMessage m = addMessage(c, SenderType.CUSTOMER, c.getCustomerName(), normalize(rawContent));
		publishUpdated(c, m.getContent());
		return ChatMessageDto.from(m);
	}

	public void closeByCustomer(Long conversationId) {
		Conversation c = find(conversationId);
		if (!c.isClosed()) {
			close(c, c.getCustomerName() + " đã kết thúc cuộc trò chuyện.");
		}
	}

	// ---------------------------------------------------------------- nhân viên

	/** Nhân viên nhận xử lý một phiên đang chờ. */
	public ConversationDto claim(Long conversationId, Long agentId) {
		Conversation c = findOpen(conversationId);
		SupportAgent agent = agentRepository.findById(agentId)
				.orElseThrow(() -> new ChatException("Nhân viên không tồn tại."));
		assignIfNeeded(c, agent);
		return ConversationDto.from(c, lastMessageOf(c.getId()));
	}

	public ChatMessageDto sendAgentMessage(Long conversationId, Long agentId, String rawContent) {
		String content = normalize(rawContent);
		Conversation c = findOpen(conversationId);
		SupportAgent agent = agentRepository.findById(agentId)
				.orElseThrow(() -> new ChatException("Nhân viên không tồn tại."));
		assignIfNeeded(c, agent);
		ChatMessage m = addMessage(c, SenderType.AGENT, agent.getFullName(), content);
		publishUpdated(c, m.getContent());
		return ChatMessageDto.from(m);
	}

	public void closeByAgent(Long conversationId, Long agentId) {
		Conversation c = findOpen(conversationId);
		ensureOwnedBy(c, agentId);
		String agentName = c.getAgent() == null ? "Nhân viên" : c.getAgent().getFullName();
		close(c, agentName + " đã kết thúc cuộc trò chuyện. Cảm ơn bạn đã liên hệ!");
	}

	// ---------------------------------------------------------------- truy vấn

	@Transactional(readOnly = true)
	public ConversationDto getConversation(Long conversationId) {
		return ConversationDto.from(find(conversationId), lastMessageOf(conversationId));
	}

	@Transactional(readOnly = true)
	public List<ChatMessageDto> getMessages(Long conversationId) {
		find(conversationId);
		return messageRepository.findByConversationIdOrderBySentAtAscIdAsc(conversationId).stream()
				.map(ChatMessageDto::from).toList();
	}

	@Transactional(readOnly = true)
	public List<ConversationDto> listOpenConversations() {
		return conversationRepository
				.findByStatusInOrderByUpdatedAtDesc(EnumSet.of(ConversationStatus.WAITING, ConversationStatus.ACTIVE))
				.stream().map(c -> ConversationDto.from(c, lastMessageOf(c.getId()))).toList();
	}

	/** Lịch sử các phiên đã kết thúc (50 phiên gần nhất) để nhân viên xem lại. */
	@Transactional(readOnly = true)
	public List<ConversationDto> listClosedConversations() {
		return conversationRepository.findTop50ByStatusOrderByClosedAtDescIdDesc(ConversationStatus.CLOSED).stream()
				.map(c -> ConversationDto.from(c, lastMessageOf(c.getId()))).toList();
	}

	// ---------------------------------------------------------------- nội bộ

	/** Chuẩn hóa và kiểm tra nội dung tin nhắn. */
	String normalize(String raw) {
		String content = raw == null ? "" : raw.strip();
		if (content.isEmpty()) {
			throw new ChatException("Tin nhắn không được để trống.");
		}
		if (content.length() > properties.maxMessageLength()) {
			throw new ChatException("Tin nhắn tối đa " + properties.maxMessageLength() + " ký tự.");
		}
		return content;
	}

	private void assignIfNeeded(Conversation c, SupportAgent agent) {
		if (c.getAgent() == null) {
			c.setAgent(agent);
			c.setStatus(ConversationStatus.ACTIVE);
			c.setUpdatedAt(LocalDateTime.now());
			ChatMessage m = addMessage(c, SenderType.SYSTEM, SYSTEM_NAME,
					agent.getFullName() + " đã tham gia hỗ trợ bạn.");
			publishUpdated(c, m.getContent());
			return;
		}
		ensureOwnedBy(c, agent.getId());
	}

	private void ensureOwnedBy(Conversation c, Long agentId) {
		if (c.getAgent() != null && !c.getAgent().getId().equals(agentId)) {
			throw new ChatException("Phiên #" + c.getId() + " đang do " + c.getAgent().getFullName() + " xử lý.");
		}
	}

	private void close(Conversation c, String systemText) {
		c.setStatus(ConversationStatus.CLOSED);
		c.setClosedAt(LocalDateTime.now());
		c.setUpdatedAt(c.getClosedAt());
		ChatMessage m = addMessage(c, SenderType.SYSTEM, SYSTEM_NAME, systemText);
		events.publishEvent(new ConversationEvent(ConversationEvent.Type.CLOSED, ConversationDto.from(c, m.getContent())));
	}

	private ChatMessage addMessage(Conversation c, SenderType type, String senderName, String content) {
		ChatMessage m = new ChatMessage();
		m.setConversation(c);
		m.setSenderType(type);
		m.setSenderName(senderName);
		m.setContent(content);
		m.setSentAt(LocalDateTime.now());
		messageRepository.save(m);
		c.setUpdatedAt(m.getSentAt());
		events.publishEvent(ChatMessageDto.from(m));
		return m;
	}

	private void publishUpdated(Conversation c, String lastMessage) {
		events.publishEvent(new ConversationEvent(ConversationEvent.Type.UPDATED, ConversationDto.from(c, lastMessage)));
	}

	private Conversation find(Long id) {
		return conversationRepository.findById(id)
				.orElseThrow(() -> new ChatException("Không tìm thấy phiên chat #" + id + "."));
	}

	private Conversation findOpen(Long id) {
		Conversation c = find(id);
		if (c.isClosed()) {
			throw new ChatException("Phiên chat #" + id + " đã kết thúc.");
		}
		return c;
	}

	private String lastMessageOf(Long conversationId) {
		return messageRepository.findFirstByConversationIdOrderBySentAtDescIdDesc(conversationId)
				.map(ChatMessage::getContent).orElse("");
	}
}
