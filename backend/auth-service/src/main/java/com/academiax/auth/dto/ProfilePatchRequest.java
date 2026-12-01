package com.academiax.auth.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ProfilePatchRequest {
    @Size(min = 2, max = 100, message = "Name must be between 2 and 100 characters")
    private String name;

    @Size(min = 2, max = 100, message = "Department must be between 2 and 100 characters")
    private String department;
}
