package vn.iotstar.chat.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	/** Chặn các trang /agent/** khi nhân viên chưa đăng nhập. */
	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(new HandlerInterceptor() {
			@Override
			public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
					throws Exception {
				HttpSession session = request.getSession(false);
				if (session != null && session.getAttribute(SessionKeys.AGENT_ID) != null) {
					return true;
				}
				if (request.getRequestURI().startsWith(request.getContextPath() + "/agent/api/")) {
					response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
				} else {
					response.sendRedirect(request.getContextPath() + "/agent/login");
				}
				return false;
			}
		}).addPathPatterns("/agent", "/agent/**").excludePathPatterns("/agent/login");
	}
}
