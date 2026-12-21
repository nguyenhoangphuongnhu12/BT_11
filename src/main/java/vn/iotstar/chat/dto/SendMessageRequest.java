package vn.iotstar.chat.dto;

/**
 * Payload client gửi lên khi nhắn tin. Chỉ chứa nội dung: người gửi được server
 * xác định từ phiên đăng nhập, không tin dữ liệu "sender" do client tự khai.
 */
public record SendMessageRequest(String content) {
}
