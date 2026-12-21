package vn.iotstar.chat.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import vn.iotstar.chat.entity.SupportAgent;

public interface SupportAgentRepository extends JpaRepository<SupportAgent, Long> {

	Optional<SupportAgent> findByUsername(String username);

	boolean existsByUsername(String username);
}
