package com.academiax.course;

import com.academiax.course.controller.CourseController;
import com.academiax.course.dto.CourseResponse;
import com.academiax.course.exception.GlobalExceptionHandler;
import com.academiax.course.security.ApiErrorSecurityHandler;
import com.academiax.course.security.JwtAuthenticationFilter;
import com.academiax.course.security.SecurityConfig;
import com.academiax.course.service.CourseService;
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

@WebMvcTest(controllers = CourseController.class, properties = {
        "jwt.secret=test-secret-key-for-unit-tests-must-be-32-bytes-long",
        "internal.token=test-internal-token-for-unit-tests-must-be-32-bytes"
})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, ApiErrorSecurityHandler.class,
        GlobalExceptionHandler.class})
class CourseSecurityWebMvcTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private CourseService courseService;

    private static final String VALID_COURSE = """
            {"code":"CSSEC","title":"Secure Course","description":"test","department":"Computer Science","level":"UNDERGRADUATE",
             "credits":3,"totalSeats":10,"tuitionFee":1000,"semester":"Fall 2026","academicYear":"2026-27",
             "enrollmentDeadline":"2027-01-01T00:00:00"}""";

    @Test
    void anonymousWriteReturns401ApiError() throws Exception {
        mvc.perform(post("/courses").contentType(MediaType.APPLICATION_JSON).content(VALID_COURSE))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/courses"))
                .andExpect(jsonPath("$.fieldErrors").exists());
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void studentWriteReturns403ApiError() throws Exception {
        mvc.perform(post("/courses").contentType(MediaType.APPLICATION_JSON).content(VALID_COURSE))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.path").value("/courses"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminWriteSucceeds() throws Exception {
        when(courseService.createCourse(any(), isNull(), isNull())).thenReturn(
                CourseResponse.builder().id(9L).code("CSSEC").build());

        mvc.perform(post("/courses").contentType(MediaType.APPLICATION_JSON).content(VALID_COURSE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(9));
    }
}
