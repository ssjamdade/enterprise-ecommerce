package com.ecommerce.notification.dto;

import jakarta.validation.constraints.Email;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TestEmailRequest {
    @Email(message = "Please provide a valid email address.")
    private String recipientEmail;
}
