package com.academiax.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class UpiConfirmRequest {
    @NotBlank(message = "UTR is required")
    @Pattern(regexp = "\\d{12}", message = "UTR must contain exactly 12 digits")
    private String utr;
}
