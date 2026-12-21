/*
 * Trang chat của khách hàng.
 * Luồng: kết nối STOMP tới /ws/customer (cookie phiên gửi kèm handshake)
 *   → SUBSCRIBE /topic/conversations/{id}         (tin nhắn mới)
 *   → SUBSCRIBE /topic/conversations/{id}/typing  (đang nhập)
 *   → SUBSCRIBE /topic/conversations/{id}/status  (nhân viên nhận / kết thúc)
 *   → SUBSCRIBE /user/queue/errors                (lỗi riêng của kết nối này)
 *   → SUBSCRIBE /topic/presence                   (nhân viên online / offline)
 *   → SEND /app/customer/send {"content": "..."}
 */
(function () {
	'use strict';
	const C = window.ChatCommon;
	const app = document.getElementById('chat-app');
	const base = app.dataset.base;
	const conversationId = app.dataset.conversationId;
	const messages = document.getElementById('messages');
	const input = document.getElementById('input');
	const form = document.getElementById('composer');
	const connState = document.getElementById('conn-state');
	const agentInfo = document.getElementById('agent-info');
	const showTyping = C.typingIndicator(document.getElementById('typing'));
	let closed = app.dataset.status === 'CLOSED';
	let agentId = app.dataset.agentId ? Number(app.dataset.agentId) : null;
	let presence = null;
	const presenceEl = document.getElementById('presence');

	/** Hiện nhân viên phụ trách online/offline, hoặc số nhân viên đang trực nếu chưa ai nhận. */
	function renderPresence() {
		if (closed || !presence) {
			presenceEl.textContent = '';
			return;
		}
		let online, text;
		if (agentId) {
			online = presence.agents.some((a) => a.id === agentId);
			text = online ? 'Nhân viên đang trực tuyến' : 'Nhân viên tạm thời offline · tin nhắn vẫn được lưu lại';
		} else {
			online = presence.onlineCount > 0;
			text = online ? presence.onlineCount + ' nhân viên đang trực tuyến'
				: 'Chưa có nhân viên trực tuyến · tin nhắn vẫn được lưu lại';
		}
		presenceEl.dataset.state = online ? 'online' : 'offline';
		presenceEl.textContent = text;
	}

	function onPresence(p) {
		presence = p;
		renderPresence();
	}

	messages.scrollTop = messages.scrollHeight;

	function applyStatus(conversation) {
		if (conversation.agentName) agentInfo.textContent = 'Nhân viên: ' + conversation.agentName;
		if (conversation.agentId) agentId = conversation.agentId;
		if (conversation.status === 'CLOSED') {
			closed = true;
			form.hidden = true;
			document.getElementById('btn-close').hidden = true;
			document.getElementById('closed-box').hidden = false;
			client.deactivate();
		}
		renderPresence();
	}

	/** Sau khi (re)connect, tải lại lịch sử để bù các tin nhắn bị lỡ khi mất mạng. */
	async function resync() {
		const [msgRes, statusRes] = await Promise.all([fetch(base + 'chat/messages'), fetch(base + 'chat/status')]);
		if (msgRes.ok) (await msgRes.json()).forEach((m) => C.renderMessage(messages, m));
		if (statusRes.ok) applyStatus(await statusRes.json());
	}

	const client = C.createStompClient(C.wsUrl(base, 'ws/customer'), {
		onConnect: () => {
			C.setConnState(connState, 'online');
			const topic = '/topic/conversations/' + conversationId;
			client.subscribe(topic, (frame) => C.renderMessage(messages, JSON.parse(frame.body)));
			client.subscribe(topic + '/typing', (frame) => showTyping(JSON.parse(frame.body), 'CUSTOMER'));
			client.subscribe(topic + '/status', (frame) => applyStatus(JSON.parse(frame.body)));
			client.subscribe('/user/queue/errors', (frame) => C.toast(JSON.parse(frame.body).message));
			client.subscribe('/topic/presence', (frame) => onPresence(JSON.parse(frame.body)));
			fetch(base + 'api/presence').then((r) => r.json()).then(onPresence).catch(() => {});
			resync().catch(() => {});
		},
		onClose: () => {
			if (!closed) C.setConnState(connState, 'offline');
		},
	});

	C.bindComposer(form, input,
		(content) => {
			if (!client.connected) {
				C.toast('Chưa kết nối tới máy chủ, vui lòng chờ...');
				return false;
			}
			client.publish({ destination: '/app/customer/send', body: JSON.stringify({ content }) });
			return true;
		},
		(typing) => client.connected && client.publish({ destination: '/app/customer/typing', body: String(typing) }));

	document.getElementById('btn-close').addEventListener('click', () => {
		if (client.connected && confirm('Kết thúc cuộc trò chuyện này?')) {
			client.publish({ destination: '/app/customer/close' });
		}
	});

	if (closed) {
		applyStatus({ status: 'CLOSED' });
	} else {
		client.activate();
	}
})();
