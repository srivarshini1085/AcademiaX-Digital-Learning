package com.academiax.payment.config;

import com.academiax.payment.exception.ConflictException;
import com.academiax.payment.exception.DeadlinePassedException;
import com.academiax.payment.exception.ForbiddenException;
import com.academiax.payment.exception.ResourceNotFoundException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.Response;
import feign.codec.ErrorDecoder;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

@Component
public class CustomFeignErrorDecoder implements ErrorDecoder {

    private final ErrorDecoder defaultDecoder = new Default();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public Exception decode(String methodKey, Response response) {
        String message = "Downstream service error";
        try {
            if (response.body() != null) {
                try (InputStream body = response.body().asInputStream()) {
                    String content = new String(body.readAllBytes(), StandardCharsets.UTF_8);
                    JsonNode json = objectMapper.readTree(content);
                    if (json.hasNonNull("message")) {
                        message = json.get("message").asText();
                    }
                }
            }
        } catch (Exception ex) {
            message = "Downstream service returned HTTP " + response.status();
        }

        return switch (response.status()) {
            case 400 -> new IllegalArgumentException(message);
            case 403 -> new ForbiddenException(message);
            case 404 -> new ResourceNotFoundException(message);
            case 409 -> new ConflictException(message);
            case 422 -> new DeadlinePassedException(message);
            default -> defaultDecoder.decode(methodKey, response);
        };
    }
}
