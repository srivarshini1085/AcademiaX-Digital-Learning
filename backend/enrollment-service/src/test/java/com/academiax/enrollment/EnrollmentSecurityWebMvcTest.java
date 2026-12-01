package com.academiax.enrollment;

import com.academiax.enrollment.controller.EnrollmentController;
import com.academiax.enrollment.dto.EnrollmentResponse;
import com.academiax.enrollment.exception.GlobalExceptionHandler;
import com.academiax.enrollment.security.ApiErrorSecurityHandler;
import com.academiax.enrollment.security.JwtAuthenticationFilter;
import com.academiax.enrollment.security.SecurityConfig;
import com.academiax.enrollment.service.EnrollmentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = EnrollmentController.class, properties = {
        "jwt.secret=test-secret-key-for-unit-tests-must-be-32-bytes-long",
        "internal.token=test-internal-token-for-unit-tests-must-be-32-bytes"
})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, ApiErrorSecurityHandler.class,
        GlobalExceptionHandler.class})
class EnrollmentSecurityWebMvcTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private EnrollmentService enrollmentService;

    @Test
    void anonymousWriteReturns401ApiError() throws Exception {
        mvc.perform(post("/enrollments").contentType(MediaType.APPLICATION_JSON).content("{\"courseId\":5}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/enrollments"));
    }

    @Test
    @WithMockUser(roles = "INSTRUCTOR")
    void instructorEnrollmentReturns403ApiError() throws Exception {
        mvc.perform(post("/enrollments").contentType(MediaType.APPLICATION_JSON).content("{\"courseId\":5}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void studentEnrollmentSucceeds() throws Exception {
        when(enrollmentService.holdSeat(any(), isNull(), isNull()))
                .thenReturn(EnrollmentResponse.builder().id(17L).build());

        mvc.perform(post("/enrollments").contentType(MediaType.APPLICATION_JSON).content("{\"courseId\":5}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(17));
    }
}
