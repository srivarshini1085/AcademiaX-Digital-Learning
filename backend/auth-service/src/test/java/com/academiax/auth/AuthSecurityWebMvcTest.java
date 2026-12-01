package com.academiax.auth;

import com.academiax.auth.controller.AuthController;
import com.academiax.auth.exception.GlobalExceptionHandler;
import com.academiax.auth.security.ApiErrorSecurityHandler;
import com.academiax.auth.security.CustomUserDetailsService;
import com.academiax.auth.security.JwtAuthenticationFilter;
import com.academiax.auth.security.JwtService;
import com.academiax.auth.config.SecurityConfig;
import com.academiax.auth.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.data.domain.Page;

@WebMvcTest(controllers = AuthController.class, properties = {
        "jwt.secret=test-secret-key-for-unit-tests-must-be-32-bytes-long"
})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, ApiErrorSecurityHandler.class,
        GlobalExceptionHandler.class})
class AuthSecurityWebMvcTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private AuthService authService;

    @MockBean
    private CustomUserDetailsService userDetailsService;

    @MockBean
    private JwtService jwtService;

    @Test
    void anonymousProfileReturns401ApiError() throws Exception {
        mvc.perform(get("/auth/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/auth/profile"));
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void studentUserAdminRouteReturns403ApiError() throws Exception {
        mvc.perform(get("/auth/users"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminUserRouteSucceeds() throws Exception {
        when(authService.listUsers(isNull(), isNull(), isNull(), any()))
                .thenReturn(Page.empty());

        mvc.perform(get("/auth/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }
}
