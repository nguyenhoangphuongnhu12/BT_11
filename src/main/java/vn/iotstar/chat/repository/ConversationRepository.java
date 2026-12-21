package vn.iotstar.chat.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import vn.iotstar.chat.entity.Conversation;
import vn.iotstar.chat.entity.ConversationStatus;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

	/** Danh sách phiên cho màn hình nhân viên, phiên mới cập nhật lên đầu. */
	@EntityGraph(attributePaths = "agent")
	List<Conversation> findByStatusInOrderByUpdatedAtDesc(Collection<ConversationStatus> statuses);

	/** Lịch sử: tối đa 50 phiên đã kết thúc gần nhất, phiên vừa đóng lên đầu. */
	@EntityGraph(attributePaths = "agent")
	List<Conversation> findTop50ByStatusOrderByClosedAtDescIdDesc(ConversationStatus status);
}
