package com.academiax.payment;

import com.academiax.payment.controller.PaymentController;
import com.academiax.payment.dto.PaymentResponse;
import com.academiax.payment.exception.GlobalExceptionHandler;
import com.academiax.payment.security.ApiErrorSecurityHandler;
import com.academiax.payment.security.JwtAuthenticationFilter;
import com.academiax.payment.security.OwnershipAuthorization;
import com.academiax.payment.security.SecurityConfig;
import com.academiax.payment.service.PaymentService;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = PaymentController.class, properties = {
        "jwt.secret=test-secret-key-for-unit-tests-must-be-32-bytes-long",
        "internal.token=test-internal-token-for-unit-tests-must-be-32-bytes"
})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, ApiErrorSecurityHandler.class,
        GlobalExceptionHandler.class})
class PaymentSecurityWebMvcTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private PaymentService paymentService;

    @MockBean(name = "ownership")
    private OwnershipAuthorization ownershipAuthorization;

    private static final String VALID_PAYMENT = """
            {"enrollmentId":5,"cardNumber":"4242424242424242","cardHolder":"Test Student","expiry":"12/30","cvv":"123"}""";

    @Test
    void anonymousWriteReturns401ApiError() throws Exception {
        mvc.perform(post("/payments").contentType(MediaType.APPLICATION_JSON).content(VALID_PAYMENT))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/payments"));
    }

    @Test
    @WithMockUser(roles = "INSTRUCTOR")
    void instructorPaymentReturns403ApiError() throws Exception {
        mvc.perform(post("/payments").contentType(MediaType.APPLICATION_JSON).content(VALID_PAYMENT))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void studentPaymentSucceeds() throws Exception {
        when(paymentService.processPayment(any(), isNull(), isNull(), isNull()))
                .thenReturn(PaymentResponse.builder().id(23L).build());

        mvc.perform(post("/payments").contentType(MediaType.APPLICATION_JSON).content(VALID_PAYMENT))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(23));
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void upiConfirmationRejectsMalformedUtr() throws Exception {
        when(ownershipAuthorization.ownsPayment(anyLong(), any())).thenReturn(true);

        mvc.perform(post("/payments/upi/23/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"utr\":\"12345\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void upiConfirmationChecksPaymentOwnership() throws Exception {
        when(ownershipAuthorization.ownsPayment(anyLong(), any())).thenReturn(false);

        mvc.perform(post("/payments/upi/23/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"utr\":\"123456789012\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }
}
