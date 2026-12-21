/*
 * Trang làm việc của nhân viên.
 * - SUBSCRIBE /topic/agent/conversations: danh sách phiên cập nhật realtime.
 * - Khi chọn một phiên: tải lịch sử qua REST rồi SUBSCRIBE các topic của phiên đó.
 * - Nhận / gửi / kết thúc qua SEND /app/agent/conversations/{id}/(claim|send|close).
 * - SUBSCRIBE /topic/presence: danh sách nhân viên đang trực (online/offline).
 * - Tab "Đã kết thúc": tải lịch sử qua GET /agent/api/conversations/closed, xem lại ở chế độ chỉ đọc.
 */
(function () {
	'use strict';
	const C = window.ChatCommon;
	const app = document.getElementById('agent-app');
	const base = app.dataset.base;
	const myAgentId = Number(app.dataset.agentId);
	const $ = (id) => document.getElementById(id);
	const list = $('conversations');
	const messages = $('messages');
	const input = $('input');
	const form = $('composer');
	const showTyping = C.typingIndicator($('typing'));
	const STATUS_TEXT = { WAITING: 'Đang chờ', ACTIVE: 'Đang hỗ trợ', CLOSED: 'Đã kết thúc' };

	const conversations = new Map(); // id -> ConversationDto (phiên đang mở)
	const closedConversations = new Map(); // id -> ConversationDto (lịch sử)
	const unread = new Set();
	let tab = 'open'; // 'open' | 'closed'
	let closedLoaded = false;
	let selectedId = null;
	let selectedSubs = [];

	// ------------------------------------------------------------------ danh sách
	const byUpdatedDesc = (a, b) => (b.updatedAt || '').localeCompare(a.updatedAt || '');
	const find = (id) => conversations.get(id) || closedConversations.get(id);

	function formatDateTime(iso) {
		if (!iso) return '';
		return new Date(iso).toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit' });
	}

	function renderList() {
		const openItems = [...conversations.values()].filter((c) => c.status !== 'CLOSED');
		$('count-open').textContent = openItems.length;
		const items = tab === 'open'
			? [...conversations.values()].filter((c) => c.status !== 'CLOSED' || c.id === selectedId).sort(byUpdatedDesc)
			: [...closedConversations.values()].sort(byUpdatedDesc);
		list.replaceChildren(...items.map((c) => {
			const li = document.createElement('li');
			li.className = 'conv' + (c.id === selectedId ? ' selected' : '') + (unread.has(c.id) ? ' unread' : '');
			li.dataset.id = c.id;

			const top = document.createElement('div');
			top.className = 'conv-top';
			const name = document.createElement('strong');
			name.textContent = '#' + c.id + ' ' + c.customerName;
			const badge = document.createElement('span');
			if (tab === 'closed') {
				badge.className = 'conv-time';
				badge.textContent = formatDateTime(c.updatedAt);
			} else {
				badge.className = 'badge ' + c.status.toLowerCase();
				badge.textContent = c.agentId && c.agentId !== myAgentId && c.status === 'ACTIVE'
					? c.agentName : STATUS_TEXT[c.status];
			}
			top.append(name, badge);

			const last = document.createElement('div');
			last.className = 'conv-last muted';
			last.textContent = c.lastMessage || '';

			li.append(top, last);
			li.addEventListener('click', () => select(c.id));
			return li;
		}));
		$('empty-list').textContent = tab === 'open' ? 'Chưa có khách nào cần hỗ trợ.' : 'Chưa có phiên nào kết thúc.';
		$('empty-list').hidden = items.length > 0;
	}

	async function loadClosed() {
		const res = await fetch(base + 'agent/api/conversations/closed');
		if (res.status === 401) return (location.href = base + 'agent/login');
		closedConversations.clear();
		(await res.json()).forEach((c) => closedConversations.set(c.id, c));
		closedLoaded = true;
		renderList();
	}

	function switchTab(name) {
		tab = name;
		$('tab-open').classList.toggle('active', name === 'open');
		$('tab-closed').classList.toggle('active', name === 'closed');
		$('tab-open').setAttribute('aria-selected', String(name === 'open'));
		$('tab-closed').setAttribute('aria-selected', String(name === 'closed'));
		renderList();
		if (name === 'closed') loadClosed().catch(() => C.toast('Không tải được lịch sử phiên'));
	}

	async function loadConversations() {
		const res = await fetch(base + 'agent/api/conversations');
		if (res.status === 401) return (location.href = base + 'agent/login');
		const data = await res.json();
		conversations.clear();
		data.forEach((c) => conversations.set(c.id, c));
		if (selectedId && !conversations.has(selectedId)) {
			const one = await fetch(base + 'agent/api/conversations/' + selectedId);
			if (one.ok) conversations.set(selectedId, await one.json());
		}
		renderList();
		if (selectedId) updatePanel();
	}

	function onConversationEvent(event) {
		const c = event.conversation;
		conversations.set(c.id, c);
		if (event.type === 'CLOSED' && closedLoaded) closedConversations.set(c.id, c);
		if (c.id !== selectedId && event.type !== 'CLOSED') unread.add(c.id);
		if (event.type === 'CLOSED') unread.delete(c.id);
		if (event.type === 'CREATED') C.toast('Khách hàng mới: ' + c.customerName);
		renderList();
		if (c.id === selectedId) updatePanel();
	}

	// ------------------------------------------------------------------ khung chat
	function updatePanel() {
		const c = find(selectedId);
		if (!c) return;
		$('chat-title').textContent = 'Phiên #' + c.id + ' · ' + c.customerName;
		$('chat-sub').textContent = [c.customerEmail, STATUS_TEXT[c.status], c.agentName ? 'NV: ' + c.agentName : null]
			.filter(Boolean).join(' · ');
		const mine = c.agentId === myAgentId;
		const canReply = c.status === 'WAITING' || (c.status === 'ACTIVE' && mine);
		$('btn-claim').hidden = c.status !== 'WAITING';
		$('btn-close').hidden = !(c.status === 'ACTIVE' && mine);
		form.hidden = !canReply;
		$('readonly-note').hidden = c.status !== 'CLOSED';
	}

	async function select(id) {
		selectedId = id;
		unread.delete(id);
		selectedSubs.forEach((s) => s.unsubscribe());
		selectedSubs = [];
		messages.replaceChildren();
		$('typing').textContent = '';
		$('placeholder').hidden = true;
		$('chat-body').hidden = false;
		renderList();
		updatePanel();

		if (client.connected) subscribeSelected();
		const res = await fetch(base + 'agent/api/conversations/' + id + '/messages');
		if (res.ok && selectedId === id) (await res.json()).forEach((m) => C.renderMessage(messages, m));
		if (!form.hidden) input.focus();
	}

	function subscribeSelected() {
		const topic = '/topic/conversations/' + selectedId;
		selectedSubs = [
			client.subscribe(topic, (f) => C.renderMessage(messages, JSON.parse(f.body))),
			client.subscribe(topic + '/typing', (f) => showTyping(JSON.parse(f.body), 'AGENT')),
		];
	}

	function send(action, body) {
		if (!client.connected) {
			C.toast('Chưa kết nối tới máy chủ');
			return false;
		}
		client.publish({
			destination: '/app/agent/conversations/' + selectedId + '/' + action,
			body: body === undefined ? '' : JSON.stringify(body),
		});
		return true;
	}

	// ------------------------------------------------------------------ online
	const MAX_CHIPS = 3; // hiện tối đa 3 tên, còn lại gộp thành "+N" để thanh không bị tràn

	function renderPresence(p) {
		// bản thân luôn đứng đầu, những người khác giữ thứ tự server trả về
		const agents = [...p.agents].sort((a, b) => (b.id === myAgentId) - (a.id === myAgentId));
		const label = (a) => (a.id === myAgentId ? a.name + ' (bạn)' : a.name);
		const chips = agents.slice(0, MAX_CHIPS).map((a) => {
			const chip = document.createElement('span');
			chip.className = 'agent-chip' + (a.id === myAgentId ? ' me' : '');
			chip.textContent = label(a);
			chip.title = label(a);
			return chip;
		});
		const hidden = agents.slice(MAX_CHIPS);
		if (hidden.length) {
			const more = document.createElement('span');
			more.className = 'agent-chip more';
			more.textContent = '+' + hidden.length;
			more.title = hidden.map(label).join('\n'); // rê chuột để xem những người còn lại
			chips.push(more);
		}
		$('online-count').textContent = '(' + agents.length + ')';
		$('online-agents').replaceChildren(...chips);
	}

	// ------------------------------------------------------------------ STOMP
	const client = C.createStompClient(C.wsUrl(base, 'ws/agent'), {
		onConnect: () => {
			C.setConnState($('conn-state'), 'online');
			client.subscribe('/topic/agent/conversations', (f) => onConversationEvent(JSON.parse(f.body)));
			client.subscribe('/user/queue/errors', (f) => C.toast(JSON.parse(f.body).message));
			client.subscribe('/topic/presence', (f) => renderPresence(JSON.parse(f.body)));
			fetch(base + 'api/presence').then((r) => r.json()).then(renderPresence).catch(() => {});
			// sau khi kết nối lại: subscribe lại phiên đang mở và tải lại lịch sử
			if (selectedId) select(selectedId);
			loadConversations().catch(() => {});
		},
		onClose: () => C.setConnState($('conn-state'), 'offline'),
	});

	C.bindComposer(form, input,
		(content) => send('send', { content }),
		(typing) => client.connected && selectedId && client.publish({
			destination: '/app/agent/conversations/' + selectedId + '/typing', body: String(typing),
		}));
	$('btn-claim').addEventListener('click', () => send('claim'));
	$('tab-open').addEventListener('click', () => switchTab('open'));
	$('tab-closed').addEventListener('click', () => switchTab('closed'));
	$('btn-close').addEventListener('click', () => {
		if (confirm('Kết thúc phiên hỗ trợ này?')) send('close');
	});

	client.activate();
})();
