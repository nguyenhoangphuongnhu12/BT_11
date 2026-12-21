package vn.iotstar.chat.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** Form khách hàng điền để bắt đầu chat. */
@Data
public class StartChatForm {

	@NotBlank(message = "Vui lòng nhập họ tên")
	@Size(max = 100, message = "Họ tên tối đa 100 ký tự")
	private String customerName;

	@Email(message = "Email không hợp lệ")
	@Size(max = 150, message = "Email tối đa 150 ký tự")
	private String customerEmail;
}
