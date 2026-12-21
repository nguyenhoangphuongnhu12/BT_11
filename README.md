# Chat hỗ trợ khách hàng – WebSocket + Spring Boot

Ứng dụng chat realtime giữa khách hàng và nhân viên hỗ trợ, dùng WebSocket (STOMP) + Spring Boot + SQL Server.

**Sinh viên:** Nguyễn Hoàng Phương Như – MSSV 24110042

## Chức năng

- **Khách hàng:** nhập tên để mở phiên chat, nhắn tin realtime, thấy "đang nhập...", thấy nhân viên online/offline, kết thúc và mở phiên mới.
- **Nhân viên:** đăng nhập, nhận phiên, trả lời, kết thúc phiên, xem lại lịch sử phiên đã kết thúc, xem ai đang trực.

## Công nghệ

Java 21 · Spring Boot 4.2 · WebSocket/STOMP · Thymeleaf · Spring Data JPA · SQL Server · BCrypt · JUnit + H2

## Cài đặt & chạy

1. Tạo file `.env` từ `.env.example` và điền thông tin thật (DB, tài khoản nhân viên). File `.env` **không** được đưa lên Git.
2. Tạo CSDL: chạy `database/reset.sql` (tạo database `websocket_chat` và các bảng; nếu đã có sẽ xóa và tạo lại).
3. Chạy ứng dụng:
   ```bash
   ./mvnw spring-boot:run
   ```
4. Mở trình duyệt:
   - Khách hàng: http://localhost:8080/
   - Nhân viên: http://localhost:8080/agent/login

Tài khoản nhân viên được tạo tự động lần chạy đầu từ các biến `SUPPORT_AGENT_*` / `SUPPORT_AGENT2_*` trong `.env`.

## Kiểm thử

```bash
./mvnw test
```

Postman collection: `postman/websocket-chat.postman_collection.json`.
