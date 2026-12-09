package com.ticketbooking.user;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ticketbooking.TestcontainersConfiguration;
import com.ticketbooking.support.TestAuth;
import com.ticketbooking.support.TestAuth.TestUser;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Bổ sung Mốc 2 – admin: tìm user, khoá/mở khoá, số liệu tổng quan. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestAuth.class})
class AdminConsoleIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestAuth auth;

    @Test
    void searchUsers_byKeywordRoleAndEnabled() throws Exception {
        TestUser admin = auth.admin();
        TestUser staff = auth.staff();
        String keyword = staff.email().substring(5, 20);           // một đoạn của UUID trong email: chỉ khớp đúng user này

        mvc.perform(get("/api/v1/admin/users").param("q", keyword).header("Authorization", admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(staff.id().toString()))
                .andExpect(jsonPath("$.content[0].role").value("STAFF"))
                .andExpect(jsonPath("$.content[0].enabled").value(true));

        mvc.perform(get("/api/v1/admin/users").param("q", keyword).param("role", "ORGANIZER")
                        .header("Authorization", admin.bearer()))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/admin/users").param("q", keyword).param("enabled", "false")
                        .header("Authorization", admin.bearer()))
                .andExpect(jsonPath("$.totalElements").value(0));

        // % và _ là ký tự thường, không phải ký tự đại diện: "%" không được khớp mọi user
        mvc.perform(get("/api/v1/admin/users").param("q", "%").header("Authorization", admin.bearer()))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void nonAdmin_getsProblemDetail403() throws Exception {
        mvc.perform(get("/api/v1/admin/users").header("Authorization", auth.organizer().bearer()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void lockUser_kicksAllSessionsImmediately_andBlocksLogin_untilUnlocked() throws Exception {
        TestUser admin = auth.admin();
        TestUser user = auth.customer();

        setEnabled(admin, user.id(), false).andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));

        mvc.perform(get("/api/v1/users/me").header("Authorization", user.bearer()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));
        mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + user.refreshToken() + "\"}"))
                .andExpect(status().isUnauthorized());
        login(user.email()).andExpect(status().isUnauthorized());

        setEnabled(admin, user.id(), true).andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(true));
        login(user.email()).andExpect(status().isOk());
    }

    @Test
    void cannotLockAdmin_andBodyIsRequired() throws Exception {
        TestUser admin = auth.admin();
        setEnabled(admin, auth.admin().id(), false)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("USER_NOT_MODIFIABLE"));
        mvc.perform(put("/api/v1/admin/users/{id}/enabled", auth.customer().id()).header("Authorization", admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.enabled").exists());
        setEnabled(admin, UUID.randomUUID(), false).andExpect(status().isNotFound());
    }

    @Test
    void stats_coverEveryRoleAndStatus() throws Exception {
        mvc.perform(get("/api/v1/admin/stats").header("Authorization", auth.admin().bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usersByRole.ADMIN").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.usersByRole.STAFF").exists())          // role chưa ai có vẫn hiện, = 0
                .andExpect(jsonPath("$.eventsByStatus.CANCELLED").exists())
                .andExpect(jsonPath("$.tickets.total").value(greaterThanOrEqualTo(0)))
                .andExpect(jsonPath("$.disabledUsers").value(greaterThanOrEqualTo(0)));
    }

    private ResultActions setEnabled(TestUser admin, UUID userId, boolean enabled) throws Exception {
        return mvc.perform(put("/api/v1/admin/users/{id}/enabled", userId).header("Authorization", admin.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":" + enabled + "}"));
    }

    private ResultActions login(String email) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, TestAuth.PASSWORD)));
    }
}
