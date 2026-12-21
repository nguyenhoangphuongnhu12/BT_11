package vn.iotstar.chat.exception;

/** Lỗi nghiệp vụ chat; thông điệp được gửi lại cho đúng người dùng gây ra lỗi. */
public class ChatException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public ChatException(String message) {
		super(message);
	}
}
