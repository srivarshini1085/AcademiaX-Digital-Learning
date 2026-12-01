package com.academiax.notification;

import com.academiax.notification.controller.NotificationController;
import com.academiax.notification.dto.NotificationResponse;
import com.academiax.notification.exception.GlobalExceptionHandler;
import com.academiax.notification.security.ApiErrorSecurityHandler;
import com.academiax.notification.security.JwtAuthenticationFilter;
import com.academiax.notification.security.SecurityConfig;
import com.academiax.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = NotificationController.class, properties = {
        "jwt.secret=test-secret-key-for-unit-tests-must-be-32-bytes-long",
        "internal.token=test-internal-token-for-unit-tests-must-be-32-bytes"
})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, ApiErrorSecurityHandler.class,
        GlobalExceptionHandler.class})
class NotificationSecurityWebMvcTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private NotificationService notificationService;

    private static final String VALID_NOTIFICATION =
            "{\"userId\":5,\"title\":\"Notice\",\"message\":\"Test notification\"}";

    @Test
    void anonymousWriteReturns401ApiError() throws Exception {
        mvc.perform(post("/notifications").contentType(MediaType.APPLICATION_JSON).content(VALID_NOTIFICATION))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void studentInternalWriteReturns403ApiError() throws Exception {
        mvc.perform(post("/notifications").contentType(MediaType.APPLICATION_JSON).content(VALID_NOTIFICATION))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void internalNotificationWriteSucceeds() throws Exception {
        when(notificationService.createNotification(any()))
                .thenReturn(NotificationResponse.builder().id(31L).userId(5L).build());

        mvc.perform(post("/notifications").header("X-Internal-Token",
                        "test-internal-token-for-unit-tests-must-be-32-bytes")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_NOTIFICATION))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(31));
    }
}
