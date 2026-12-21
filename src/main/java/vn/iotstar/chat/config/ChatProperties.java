package vn.iotstar.chat.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình nghiệp vụ chat, đọc từ application.properties (prefix app.chat).
 *
 * @param allowedOrigins   các origin được phép mở kết nối WebSocket
 * @param maxMessageLength độ dài tối đa của một tin nhắn
 * @param seedAgents       các tài khoản nhân viên tạo sẵn khi khởi động (lấy từ .env)
 */
@ConfigurationProperties(prefix = "app.chat")
public record ChatProperties(List<String> allowedOrigins, int maxMessageLength, List<SeedAgent> seedAgents) {

	public ChatProperties {
		allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
		if (maxMessageLength <= 0) {
			maxMessageLength = 1000;
		}
		seedAgents = seedAgents == null ? List.of() : List.copyOf(seedAgents);
	}

	public record SeedAgent(String username, String password, String fullName) {

		public boolean isConfigured() {
			return username != null && !username.isBlank() && password != null && !password.isBlank();
		}
	}
}
