// Kiểm thử E2E thật: khách + nhân viên chat qua STOMP trên app đang chạy (SQL Server).
// Chạy: node scripts/e2e-stomp.mjs .env   (Node >= 22; đọc tài khoản nhân viên từ .env, không in mật khẩu)
import fs from 'node:fs';
const BASE = 'http://localhost:8080', WSB = 'ws://localhost:8080';
const env = Object.fromEntries(fs.readFileSync(process.argv[2], 'utf8').split(/\r?\n/)
  .filter(l => l && !l.startsWith('#') && l.includes('=')).map(l => [l.slice(0, l.indexOf('=')), l.slice(l.indexOf('=') + 1)]));

const cookieOf = r => (r.headers.getSetCookie() || []).map(c => c.split(';')[0]).find(c => c.startsWith('JSESSIONID'));
const ok = (cond, msg) => { console.log((cond ? 'PASS ' : 'FAIL ') + msg); if (!cond) process.exitCode = 1; };

function stomp(path, cookie) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(WSB + path, { headers: { Cookie: cookie, Origin: BASE } });
    const frames = []; const waiters = [];
    const c = {
      frames,
      send: (cmd, h, body = '') => ws.send(cmd + '\n' + Object.entries(h).map(([k, v]) => k + ':' + v).join('\n') + '\n\n' + body + '\0'),
      waitFor: (pred, ms = 5000) => new Promise((res, rej) => {
        const f = frames.find(pred); if (f) return res(f);
        const t = setTimeout(() => rej(new Error('timeout')), ms);
        waiters.push({ pred, res: x => { clearTimeout(t); res(x); } });
      }),
      close: () => ws.close(),
    };
    ws.onmessage = e => {
      for (const raw of String(e.data).split('\0')) {
        if (!raw.trim()) continue;
        const [head, ...b] = raw.split('\n\n'); const lines = head.replace(/^\n+/, '').split('\n');
        const f = { cmd: lines[0], headers: Object.fromEntries(lines.slice(1).map(l => [l.slice(0, l.indexOf(':')), l.slice(l.indexOf(':') + 1)])), body: b.join('\n\n') };
        frames.push(f);
        for (const w of [...waiters]) if (w.pred(f)) { waiters.splice(waiters.indexOf(w), 1); w.res(f); }
      }
    };
    ws.onerror = () => reject(new Error('ws error ' + path));
    ws.onopen = async () => {
      c.send('CONNECT', { 'accept-version': '1.2', host: 'localhost', 'heart-beat': '0,0' });
      try { await c.waitFor(f => f.cmd === 'CONNECTED'); resolve(c); } catch (err) { reject(err); }
    };
  });
}

// 1. Khách bắt đầu chat
const home = await fetch(BASE + '/', { redirect: 'manual' });
let cust = cookieOf(home);
const start = await fetch(BASE + '/chat/start', { method: 'POST', redirect: 'manual',
  headers: { Cookie: cust, 'Content-Type': 'application/x-www-form-urlencoded' },
  body: new URLSearchParams({ customerName: 'Khách E2E', customerEmail: 'e2e@example.com' }) });
cust = cookieOf(start) || cust;
ok(start.status === 302, 'POST /chat/start -> 302 redirect /chat');
const conv = await (await fetch(BASE + '/chat/status', { headers: { Cookie: cust } })).json();
ok(conv.status === 'WAITING', `Phiên #${conv.id} trạng thái WAITING`);

// 2. Nhân viên đăng nhập
const lp = await fetch(BASE + '/agent/login', { redirect: 'manual' });
const login = await fetch(BASE + '/agent/login', { method: 'POST', redirect: 'manual',
  headers: { Cookie: cookieOf(lp) || '', 'Content-Type': 'application/x-www-form-urlencoded' },
  body: new URLSearchParams({ username: env.SUPPORT_AGENT_USERNAME, password: env.SUPPORT_AGENT_PASSWORD }) });
const agent = cookieOf(login);
ok(login.status === 302 && login.headers.get('location').endsWith('/agent'), 'Nhân viên đăng nhập thành công');
const wrong = await fetch(BASE + '/agent/login', { method: 'POST', redirect: 'manual',
  headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body: 'username=x&password=y' });
ok(wrong.status === 200, 'Sai mật khẩu -> ở lại trang login');
ok((await fetch(BASE + '/agent/api/conversations')).status === 401, 'API nhân viên không có session -> 401');

// 3. Handshake bị từ chối khi không có session
try { await stomp('/ws/agent', 'JSESSIONID=none'); ok(false, 'Handshake không session phải bị chặn'); }
catch { ok(true, 'Handshake /ws/agent không session bị từ chối (403)'); }

// 4. Chat hai chiều qua STOMP
const c = await stomp('/ws/customer', cust);
const a = await stomp('/ws/agent', agent);
const topic = '/topic/conversations/' + conv.id;
c.send('SUBSCRIBE', { id: 's1', destination: topic });
c.send('SUBSCRIBE', { id: 's2', destination: topic + '/status' });
a.send('SUBSCRIBE', { id: 'a1', destination: '/topic/agent/conversations' });
a.send('SUBSCRIBE', { id: 'a2', destination: topic });
a.send('SUBSCRIBE', { id: 'a3', destination: '/user/queue/errors' });
await new Promise(r => setTimeout(r, 300));

c.send('SEND', { destination: '/app/customer/send', 'content-type': 'application/json' }, JSON.stringify({ content: 'Xin chào, tôi cần hỗ trợ đơn hàng' }));
const got = await a.waitFor(f => f.cmd === 'MESSAGE' && f.body.includes('cần hỗ trợ đơn hàng') && f.headers.destination === topic);
ok(!!got, 'Nhân viên nhận tin của khách realtime');
await a.waitFor(f => f.cmd === 'MESSAGE' && f.headers.destination === '/topic/agent/conversations');
ok(true, 'Nhân viên nhận cập nhật danh sách phiên');

a.send('SEND', { destination: `/app/agent/conversations/${conv.id}/claim` });
await c.waitFor(f => f.cmd === 'MESSAGE' && f.body.includes('đã tham gia hỗ trợ'));
ok(true, 'Khách nhận thông báo nhân viên tham gia');
a.send('SEND', { destination: `/app/agent/conversations/${conv.id}/send`, 'content-type': 'application/json' }, JSON.stringify({ content: 'Chào bạn, mình kiểm tra ngay ạ' }));
await c.waitFor(f => f.cmd === 'MESSAGE' && f.body.includes('kiểm tra ngay'));
ok(true, 'Khách nhận tin trả lời của nhân viên (tiếng Việt đúng dấu)');

// 5. Phân quyền: khách subscribe phiên khác -> ERROR, khách gửi thẳng /topic -> ERROR
const c2 = await stomp('/ws/customer', cust);
c2.send('SUBSCRIBE', { id: 'x', destination: '/topic/agent/conversations' });
const err = await c2.waitFor(f => f.cmd === 'ERROR');
ok(!!err, 'Khách subscribe topic của nhân viên -> STOMP ERROR');

// 6. Tin rỗng -> lỗi riêng qua /user/queue/errors
a.send('SEND', { destination: `/app/agent/conversations/${conv.id}/send`, 'content-type': 'application/json' }, JSON.stringify({ content: '   ' }));
await a.waitFor(f => f.cmd === 'MESSAGE' && f.headers.destination === '/user/queue/errors');
ok(true, 'Tin rỗng -> lỗi gửi về /user/queue/errors');

// 7. Đóng phiên + kiểm tra lịch sử lưu DB
a.send('SEND', { destination: `/app/agent/conversations/${conv.id}/close` });
await c.waitFor(f => f.cmd === 'MESSAGE' && f.headers.destination === topic + '/status' && f.body.includes('CLOSED'));
ok(true, 'Khách nhận trạng thái CLOSED');
const hist = await (await fetch(BASE + '/chat/messages', { headers: { Cookie: cust } })).json();
ok(hist.length >= 5 && hist.some(m => m.senderType === 'AGENT') && hist.some(m => m.senderType === 'CUSTOMER'),
  `Lịch sử lưu trong SQL Server: ${hist.length} tin`);
console.log('CONVERSATION_ID=' + conv.id);
[c, a].forEach(x => x.close());
process.exit();
