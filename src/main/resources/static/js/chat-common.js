/*
 * Hàm dùng chung cho trang khách hàng và trang nhân viên.
 * Lưu ý bảo mật: mọi nội dung người dùng đều gán qua textContent (KHÔNG dùng innerHTML)
 * để tránh lỗi XSS khi một bên gửi chuỗi chứa thẻ <script>.
 */
(function () {
	'use strict';

	const SENDER_CLASS = { CUSTOMER: 'customer', AGENT: 'agent', SYSTEM: 'system' };

	/** Đổi http(s)://host/base thành ws(s)://host/base/path. */
	function wsUrl(base, path) {
		const url = new URL(base.replace(/\/?$/, '/') + path.replace(/^\//, ''), window.location.href);
		url.protocol = url.protocol === 'https:' ? 'wss:' : 'ws:';
		return url.toString();
	}

	function formatTime(iso) {
		if (!iso) return '';
		const d = new Date(iso);
		return d.toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
	}

	/** Thêm một tin nhắn vào khung chat; bỏ qua nếu đã có (tránh trùng khi đồng bộ lại). */
	function renderMessage(container, m) {
		if (m.id != null && container.querySelector('[data-id="' + m.id + '"]')) return;
		const atBottom = container.scrollHeight - container.scrollTop - container.clientHeight < 60;

		const row = document.createElement('div');
		row.className = 'msg ' + (SENDER_CLASS[m.senderType] || 'system');
		if (m.id != null) row.dataset.id = m.id;

		const meta = document.createElement('div');
		meta.className = 'meta';
		meta.textContent = m.senderName + ' · ' + formatTime(m.sentAt);

		const bubble = document.createElement('div');
		bubble.className = 'bubble';
		bubble.textContent = m.content;

		row.append(meta, bubble);
		container.append(row);
		if (atBottom || m.senderType !== 'SYSTEM') container.scrollTop = container.scrollHeight;
	}

	function setConnState(el, state) {
		const text = { connecting: 'Đang kết nối...', online: 'Đã kết nối', offline: 'Mất kết nối, đang thử lại...' };
		el.dataset.state = state;
		el.textContent = text[state] || state;
	}

	let toastTimer;
	function toast(message) {
		const el = document.getElementById('toast');
		if (!el) return alert(message);
		el.textContent = message;
		el.classList.add('show');
		clearTimeout(toastTimer);
		toastTimer = setTimeout(() => el.classList.remove('show'), 4000);
	}

	/**
	 * Gắn sự kiện cho ô nhập: Enter gửi, Shift+Enter xuống dòng,
	 * và báo "đang nhập" (gửi tối đa 1 lần / 2 giây, tắt sau 3 giây không gõ).
	 */
	function bindComposer(form, input, onSend, onTyping) {
		let typing = false, lastSent = 0, stopTimer;

		function setTyping(value) {
			if (value === typing && (!value || Date.now() - lastSent < 2000)) return;
			typing = value;
			lastSent = Date.now();
			onTyping(value);
		}

		input.addEventListener('keydown', (e) => {
			if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) {
				e.preventDefault();
				form.requestSubmit();
			}
		});
		input.addEventListener('input', () => {
			setTyping(input.value.trim().length > 0);
			clearTimeout(stopTimer);
			stopTimer = setTimeout(() => setTyping(false), 3000);
		});
		form.addEventListener('submit', (e) => {
			e.preventDefault();
			const content = input.value.trim();
			if (!content) return;
			if (onSend(content)) {
				input.value = '';
				setTyping(false);
			}
		});
	}

	/** Hiển thị "X đang nhập..." trong 4 giây kể từ sự kiện cuối. */
	function typingIndicator(el) {
		let timer;
		return function (event, ignoreSenderType) {
			if (event.senderType === ignoreSenderType) return;
			clearTimeout(timer);
			el.textContent = event.typing ? event.senderName + ' đang nhập...' : '';
			if (event.typing) timer = setTimeout(() => (el.textContent = ''), 4000);
		};
	}

	/** Tạo STOMP client (thư viện @stomp/stompjs) với heartbeat và tự kết nối lại. */
	function createStompClient(url, handlers) {
		return new StompJs.Client({
			brokerURL: url,
			reconnectDelay: 3000,
			heartbeatIncoming: 10000,
			heartbeatOutgoing: 10000,
			onConnect: handlers.onConnect,
			onWebSocketClose: handlers.onClose,
			onStompError: (frame) => toast(frame.headers['message'] || 'Lỗi STOMP'),
		});
	}

	window.ChatCommon = { wsUrl, formatTime, renderMessage, setConnState, toast, bindComposer, typingIndicator, createStompClient };
})();
