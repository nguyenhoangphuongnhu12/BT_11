package vn.iotstar.chat.service;

import java.util.Optional;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import vn.iotstar.chat.config.ChatProperties;
import vn.iotstar.chat.entity.SupportAgent;
import vn.iotstar.chat.repository.SupportAgentRepository;

/**
 * Đăng nhập nhân viên và tạo tài khoản nhân viên mặc định từ biến môi trường.
 * Mật khẩu luôn được băm bằng BCrypt và không bao giờ được ghi ra log.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentService implements ApplicationRunner {

	private final SupportAgentRepository agentRepository;
	private final PasswordEncoder passwordEncoder;
	private final ChatProperties properties;

	/** Hash giả để thời gian phản hồi như nhau dù username có tồn tại hay không. */
	private String dummyHash;

	@Transactional(readOnly = true)
	public Optional<SupportAgent> authenticate(String username, String rawPassword) {
		if (username == null || rawPassword == null) {
			return Optional.empty();
		}
		Optional<SupportAgent> agent = agentRepository.findByUsername(username.strip());
		if (agent.isEmpty()) {
			passwordEncoder.matches(rawPassword, dummyHash());
			return Optional.empty();
		}
		return agent.filter(a -> passwordEncoder.matches(rawPassword, a.getPasswordHash()));
	}

	@Transactional
	public SupportAgent create(String username, String rawPassword, String fullName) {
		SupportAgent a = new SupportAgent();
		a.setUsername(username.strip());
		a.setPasswordHash(passwordEncoder.encode(rawPassword));
		a.setFullName(fullName == null || fullName.isBlank() ? username.strip() : fullName.strip());
		return agentRepository.save(a);
	}

	/**
	 * Tạo các nhân viên khai báo trong .env (SUPPORT_AGENT_*, SUPPORT_AGENT2_*)
	 * nếu chưa có. Tài khoản đã tồn tại thì giữ nguyên.
	 */
	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		for (ChatProperties.SeedAgent seed : properties.seedAgents()) {
			if (seed.isConfigured() && !agentRepository.existsByUsername(seed.username().strip())) {
				create(seed.username(), seed.password(), seed.fullName());
				log.info("Đã tạo tài khoản nhân viên hỗ trợ '{}'", seed.username().strip());
			}
		}
		if (agentRepository.count() == 0) {
			log.warn("Chưa có nhân viên nào. Hãy khai báo SUPPORT_AGENT_USERNAME và SUPPORT_AGENT_PASSWORD trong .env");
		}
	}

	private String dummyHash() {
		if (dummyHash == null) {
			dummyHash = passwordEncoder.encode("dummy-password-for-timing");
		}
		return dummyHash;
	}
}
