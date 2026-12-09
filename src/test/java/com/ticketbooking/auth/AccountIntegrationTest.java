package com.ticketbooking.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ticketbooking.TestcontainersConfiguration;
import com.ticketbooking.support.TestAuth;
import com.ticketbooking.support.TestAuth.TestUser;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Bổ sung Mốc 2 – tài khoản: sửa họ tên, đổi mật khẩu, quên/đặt lại mật khẩu (mail giả bằng mock). */
@Testcontainers(disabledWithoutDocker = true)
// Health check mail cần JavaMailSenderImpl thật; ở đây JavaMailSender là mock nên tắt check đó trong test này
@SpringBootTest(properties = "management.health.mail.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestAuth.class})
class AccountIntegrationTest {

    private static final Pattern TOKEN_IN_MAIL = Pattern.compile("token=(\\S+)");

    @Autowired MockMvc mvc;
    @Autowired TestAuth auth;

    /** Không có SMTP trong test: thay JavaMailSender bằng mock để bắt nội dung mail. */
    @MockitoBean JavaMailSender mailSender;

    @BeforeEach
    void resetMock() {
        clearInvocations(mailSender);
    }

    @Test
    void updateProfile_changesFullNameOnly() throws Exception {
        TestUser user = auth.customer();
        mvc.perform(put("/api/v1/users/me").header("Authorization", user.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"  Nguyễn Văn A  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Nguyễn Văn A"))
                .andExpect(jsonPath("$.email").value(user.email()));
        mvc.perform(put("/api/v1/users/me").header("Authorization", user.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void changePassword_kicksOtherSessions_currentDeviceGetsNewTokens() throws Exception {
        TestUser user = auth.customer();

        changePassword(user, "sai-mat-khau", "matkhaumoi123")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("WRONG_PASSWORD"));

        String body = changePassword(user, TestAuth.PASSWORD, "matkhaumoi123")
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String newAccess = JsonPath.read(body, "$.accessToken");

        me(user.accessToken()).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("SESSION_REVOKED"));
        refresh(user.refreshToken()).andExpect(status().isUnauthorized());
        me(newAccess).andExpect(status().isOk());

        login(user.email(), TestAuth.PASSWORD).andExpect(status().isUnauthorized());
        login(user.email(), "matkhaumoi123").andExpect(status().isOk());
    }

    @Test
    void forgotPassword_unknownEmail_stillNoContent_andSendsNothing() throws Exception {
        forgot("khong-ton-tai-" + System.nanoTime() + "@example.com").andExpect(status().isNoContent());
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void forgotThenReset_changesPassword_kicksSessions_tokenSingleUse() throws Exception {
        TestUser user = auth.customer();
        forgot(user.email()).andExpect(status().isNoContent());

        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(mail.capture());
        assertThat(mail.getValue().getTo()).containsExactly(user.email());
        Matcher m = TOKEN_IN_MAIL.matcher(mail.getValue().getText());
        assertThat(m.find()).isTrue();
        String token = m.group(1);

        reset(token, "datlai12345").andExpect(status().isNoContent());
        me(user.accessToken()).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("SESSION_REVOKED"));
        login(user.email(), "datlai12345").andExpect(status().isOk());

        reset(token, "lanhai12345").andExpect(status().isBadRequest())          // link chỉ dùng 1 lần
                .andExpect(jsonPath("$.code").value("INVALID_RESET_TOKEN"));
        reset("token-bia", "lanhai12345").andExpect(status().isBadRequest());
    }

    @Test
    void requestingNewLink_invalidatesOlderOne() throws Exception {
        TestUser user = auth.customer();
        forgot(user.email());
        forgot(user.email());
        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, org.mockito.Mockito.times(2)).send(mail.capture());
        String first = extractToken(mail.getAllValues().get(0));
        String second = extractToken(mail.getAllValues().get(1));

        reset(first, "cu123456789").andExpect(status().isBadRequest());
        reset(second, "moi123456789").andExpect(status().isNoContent());
    }

    private static String extractToken(SimpleMailMessage message) {
        Matcher m = TOKEN_IN_MAIL.matcher(message.getText());
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    private ResultActions changePassword(TestUser user, String current, String next) throws Exception {
        return mvc.perform(put("/api/v1/users/me/password").header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(current, next)));
    }

    private ResultActions forgot(String email) throws Exception {
        return mvc.perform(post("/api/v1/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\"}".formatted(email)));
    }

    private ResultActions reset(String token, String newPassword) throws Exception {
        return mvc.perform(post("/api/v1/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"%s\",\"newPassword\":\"%s\"}".formatted(token, newPassword)));
    }

    private ResultActions me(String accessToken) throws Exception {
        return mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + accessToken));
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\"}"));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)));
    }
}
