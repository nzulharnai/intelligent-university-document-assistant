package com.university.docassistant.controller;

import com.university.docassistant.config.GoogleLoginSettings;
import com.university.docassistant.config.SecurityConfig;
import com.university.docassistant.dto.AuthDtos.AuthResponse;
import com.university.docassistant.dto.AuthDtos.LoginRequest;
import com.university.docassistant.dto.AuthDtos.MessageResponse;
import com.university.docassistant.dto.GradingDtos.GradeRequest;
import com.university.docassistant.entity.Role;
import com.university.docassistant.entity.TaskStatus;
import com.university.docassistant.entity.User;
import com.university.docassistant.exception.ApiException;
import com.university.docassistant.exception.ErrorCodes;
import com.university.docassistant.repository.UserRepository;
import com.university.docassistant.security.ClientIpResolver;
import com.university.docassistant.security.CustomUserDetailsService;
import com.university.docassistant.security.JwtTokenProvider;
import com.university.docassistant.security.OAuth2FailureHandler;
import com.university.docassistant.security.OAuth2SuccessHandler;
import com.university.docassistant.security.RestSecurityErrorHandler;
import com.university.docassistant.service.AdminService;
import com.university.docassistant.service.AuthService;
import com.university.docassistant.service.DeadlineReminderService;
import com.university.docassistant.service.GradingService;
import com.university.docassistant.service.TaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The HTTP contract of the API as a browser sees it: the real SecurityConfig filter chain with the real JWT filter,
 * the real @PreAuthorize rules, Bean Validation of request bodies and GlobalExceptionHandler's error JSON
 * ({status, error, code, message, path, fieldErrors}). Only the services behind the controllers are mocks.
 */
@WebMvcTest(controllers = {AuthController.class, TaskController.class, GradingController.class, AdminController.class})
@Import({SecurityConfig.class, RestSecurityErrorHandler.class, ClientIpResolver.class, GoogleLoginSettings.class,
        CustomUserDetailsService.class, JwtTokenProvider.class})
@TestPropertySource(properties = {
        "app.jwt.secret=dGVzdC1vbmx5LWp3dC1zZWNyZXQtZm9yLWh0dHAtY29udHJhY3QtdGVzdHMtMTIz",
        "app.jwt.expiration-ms=3600000",
        "app.cors.allowed-origins=http://localhost:5173"})
class ApiHttpContractTest {

    private static final String STUDENT = "student@uni.kz";
    private static final String TEACHER = "teacher@uni.kz";
    private static final String ADMIN = "admin@uni.kz";
    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuuStoredHashOfTheCurrentPassword12";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JwtTokenProvider jwt;

    @MockBean
    private UserRepository users;
    @MockBean
    private AuthService authService;
    @MockBean
    private TaskService taskService;
    @MockBean
    private GradingService gradingService;
    @MockBean
    private AdminService adminService;
    @MockBean
    private DeadlineReminderService reminders;
    @MockBean
    private OAuth2SuccessHandler oAuth2SuccessHandler;
    @MockBean
    private OAuth2FailureHandler oAuth2FailureHandler;

    @BeforeEach
    void accounts() {
        account(STUDENT, Role.ROLE_STUDENT);
        account(TEACHER, Role.ROLE_TEACHER);
        account(ADMIN, Role.ROLE_ADMIN);
    }

    // --- Authentication -------------------------------------------------------------------------------------

    @Test
    void aProtectedEndpointWithoutATokenAnswers401WithACode() throws Exception {
        mvc.perform(get("/api/v1/tasks/my"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(ErrorCodes.AUTHENTICATION_REQUIRED))
                .andExpect(jsonPath("$.path").value("/api/v1/tasks/my"));
    }

    @Test
    void aForgedOrBrokenTokenAnswers401() throws Exception {
        mvc.perform(get("/api/v1/tasks/my").header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());
        String foreign = new JwtTokenProvider("YW5vdGhlci1rZXktdGhhdC10aGUtc2VydmVyLWRvZXMtbm90LWtub3ctMTIzNDU=",
                3_600_000).generateToken(ADMIN, Role.ROLE_ADMIN, HASH);
        mvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + foreign))
                .andExpect(status().isUnauthorized());
        verify(adminService, never()).listUsers(any(), any(), any());
    }

    @Test
    void aTokenIssuedBeforeAPasswordResetAnswers401() throws Exception {
        String token = tokenOf(STUDENT, Role.ROLE_STUDENT);
        User reset = user(STUDENT, Role.ROLE_STUDENT);
        reset.setPassword("$2a$10$zyxwvutsrqponmlkjihgfeeNewHashAfterTheResetByEmailCode1");
        when(users.findByEmail(STUDENT)).thenReturn(Optional.of(reset));

        mvc.perform(get("/api/v1/tasks/my").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aValidTokenReachesTheService() throws Exception {
        mvc.perform(as(STUDENT, Role.ROLE_STUDENT, put("/api/v1/tasks/5/status"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk());

        verify(taskService).updateStatus(5L, TaskStatus.IN_PROGRESS, STUDENT);
    }

    @Test
    void theAuthEndpointsArePublic() throws Exception {
        when(authService.login(any(), anyString()))
                .thenReturn(new AuthResponse("jwt", STUDENT, "Студент", Role.ROLE_STUDENT, false));

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"student@uni.kz\",\"password\":\"Demo12345\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("jwt"))
                .andExpect(jsonPath("$.role").value("ROLE_STUDENT"));
        mvc.perform(get("/api/v1/auth/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.google").value(false));
    }

    @Test
    void wrongCredentialsAnswer401WithTheirCode() throws Exception {
        when(authService.login(any(LoginRequest.class), anyString())).thenThrow(new ApiException(
                HttpStatus.UNAUTHORIZED, "Неверный email или пароль.", ErrorCodes.INVALID_CREDENTIALS, null));

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"student@uni.kz\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(ErrorCodes.INVALID_CREDENTIALS));
    }

    @Test
    void tooManyLoginAttemptsAnswer429WithRetryAfter() throws Exception {
        when(authService.login(any(LoginRequest.class), anyString())).thenThrow(new ApiException(
                HttpStatus.TOO_MANY_REQUESTS, "Слишком много попыток", ErrorCodes.TOO_MANY_LOGIN_ATTEMPTS, 900L));

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"student@uni.kz\",\"password\":\"wrong\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(ErrorCodes.TOO_MANY_LOGIN_ATTEMPTS))
                .andExpect(jsonPath("$.retryAfterSeconds").value(900));
    }

    // --- Validation -----------------------------------------------------------------------------------------

    @Test
    void anEmptyLoginFormIsRefusedFieldByField() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCodes.VALIDATION_FAILED))
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
        verify(authService, never()).login(any(), anyString());
    }

    @Test
    void registrationChecksEmailPasswordLengthAndName() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"short\",\"fullName\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCodes.VALIDATION_FAILED))
                .andExpect(jsonPath("$.fieldErrors.email").value("Введите корректный email"))
                .andExpect(jsonPath("$.fieldErrors.password").exists())
                .andExpect(jsonPath("$.fieldErrors.fullName").value("Введите ФИО"));
        verify(authService, never()).register(any());
    }

    @Test
    void aValidRegistrationAnswers201() throws Exception {
        when(authService.register(any())).thenReturn(new MessageResponse("Код подтверждения отправлен на ваш email"));

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"new@uni.kz\",\"password\":\"Demo12345\",\"fullName\":\"Новый Студент\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void aMalformedBodyAnswers400() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCodes.MALFORMED_REQUEST));
    }

    @Test
    void anUnknownEnumValueAnswers400() throws Exception {
        mvc.perform(as(STUDENT, Role.ROLE_STUDENT, put("/api/v1/tasks/5/status"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DONE_BY_MAGIC\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCodes.MALFORMED_REQUEST));
        verify(taskService, never()).updateStatus(any(), any(), anyString());
    }

    @Test
    void aNonNumericIdAnswers400() throws Exception {
        mvc.perform(as(STUDENT, Role.ROLE_STUDENT, put("/api/v1/tasks/abc/status"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCodes.INVALID_PARAMETER));
    }

    @Test
    void aGradeNeedsAScoreAndAShortEnoughFeedback() throws Exception {
        mvc.perform(as(TEACHER, Role.ROLE_TEACHER, put("/api/v1/tasks/9/grade"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"feedback\":\"Хорошо\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.score").exists());
        mvc.perform(as(TEACHER, Role.ROLE_TEACHER, put("/api/v1/tasks/9/grade"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\":8,\"feedback\":\"" + "a".repeat(2_001) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.feedback").exists());
        verify(gradingService, never()).grade(any(), any(), anyString());
    }

    @Test
    void aValidGradeReachesTheServiceAsTheTeacher() throws Exception {
        mvc.perform(as(TEACHER, Role.ROLE_TEACHER, put("/api/v1/tasks/9/grade"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"score\":8.5,\"feedback\":\"Хорошо\"}"))
                .andExpect(status().isOk());

        verify(gradingService).grade(eq(9L), eq(new GradeRequest(new BigDecimal("8.5"), "Хорошо")), eq(TEACHER));
    }

    @Test
    void aBusinessRuleRefusalKeepsItsStatusAndCode() throws Exception {
        when(gradingService.grade(eq(9L), any(), eq(STUDENT))).thenThrow(
                ApiException.forbidden(ErrorCodes.ACCESS_DENIED, "Access denied"));

        mvc.perform(as(STUDENT, Role.ROLE_STUDENT, put("/api/v1/tasks/9/grade"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"score\":10}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCodes.ACCESS_DENIED));
    }

    // --- Roles ----------------------------------------------------------------------------------------------

    @Test
    void onlyTheDeansOfficeReachesTheAdminApi() throws Exception {
        mvc.perform(as(STUDENT, Role.ROLE_STUDENT, get("/api/v1/admin/users")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCodes.ACCESS_DENIED));
        mvc.perform(as(TEACHER, Role.ROLE_TEACHER, get("/api/v1/admin/users")))
                .andExpect(status().isForbidden());
        verify(adminService, never()).listUsers(any(), any(), any());

        mvc.perform(as(ADMIN, Role.ROLE_ADMIN, get("/api/v1/admin/users")))
                .andExpect(status().isOk());
        verify(adminService).listUsers(any(), any(), any());
    }

    @Test
    void aTokenWithAnOutdatedRoleAnswers401() throws Exception {
        String teacherToken = tokenOf(TEACHER, Role.ROLE_TEACHER);
        when(users.findByEmail(TEACHER)).thenReturn(Optional.of(user(TEACHER, Role.ROLE_STUDENT)));   // demoted

        mvc.perform(get("/api/v1/tasks/my").header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isUnauthorized());
    }

    // --- Unexpected requests --------------------------------------------------------------------------------

    @Test
    void aWrongHttpMethodAnswers405() throws Exception {
        mvc.perform(delete("/api/v1/auth/login"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value(ErrorCodes.METHOD_NOT_ALLOWED));
    }

    @Test
    void anUnknownEndpointAnswers404ForALoggedInUser() throws Exception {
        mvc.perform(as(STUDENT, Role.ROLE_STUDENT, get("/api/v1/no-such-endpoint")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(ErrorCodes.ENDPOINT_NOT_FOUND));
    }

    // --- Helpers --------------------------------------------------------------------------------------------

    private void account(String email, Role role) {
        when(users.findByEmail(email)).thenReturn(Optional.of(user(email, role)));
    }

    private static User user(String email, Role role) {
        return User.builder().id((long) email.hashCode()).email(email).password(HASH).fullName(email)
                .role(role).emailVerified(true).build();
    }

    private String tokenOf(String email, Role role) {
        return jwt.generateToken(email, role, HASH);
    }

    private MockHttpServletRequestBuilder as(String email, Role role, MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + tokenOf(email, role));
    }
}
