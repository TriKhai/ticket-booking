package com.ticketbooking.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ticketbooking.TestcontainersConfiguration;
import com.ticketbooking.support.TestAuth;
import com.ticketbooking.support.TestAuth.TestUser;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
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

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestAuth.class})
class AdminUserIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestAuth auth;

    @Test
    void customer_cannotCallAdminApi() throws Exception {
        TestUser customer = auth.customer();
        changeRole(customer, customer.id(), "ORGANIZER").andExpect(status().isForbidden());
    }

    @Test
    void promote_oldAccessTokenKeepsOldRole_untilLoginOrRefresh() throws Exception {
        TestUser admin = auth.admin();
        TestUser user = auth.customer();

        changeRole(admin, user.id(), "ORGANIZER")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ORGANIZER"));

        // DB đã đổi, nhưng access token cũ vẫn ghi CUSTOMER: đây là "bẫy" của Task 2.0
        assertThat(rolesIn(user.accessToken())).containsExactly("CUSTOMER");

        // Refresh đọc lại user từ DB nên token mới mang role mới
        String body = mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + user.refreshToken() + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(rolesIn(JsonPath.read(body, "$.accessToken"))).containsExactly("ORGANIZER");
    }

    @Test
    void demote_revokesRefreshTokens() throws Exception {
        TestUser admin = auth.admin();
        TestUser organizer = auth.organizer();

        changeRole(admin, organizer.id(), "CUSTOMER").andExpect(status().isOk());

        mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + organizer.refreshToken() + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cannotGrantAdmin_norTouchAnotherAdmin() throws Exception {
        TestUser admin = auth.admin();
        changeRole(admin, auth.customer().id(), "ADMIN")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ROLE_NOT_ASSIGNABLE"));
        changeRole(admin, auth.admin().id(), "CUSTOMER")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ROLE_NOT_ASSIGNABLE"));
    }

    @Test
    void unknownUser_is404_unknownRole_is400() throws Exception {
        TestUser admin = auth.admin();
        changeRole(admin, UUID.randomUUID(), "ORGANIZER").andExpect(status().isNotFound());
        changeRole(admin, auth.customer().id(), "SUPERUSER").andExpect(status().isBadRequest());
    }

    @Test
    void roleChange_killsOldAccessToken_refreshGivesNewRole() throws Exception {
        TestUser admin = auth.admin();
        TestUser user = auth.customer();
        changeRole(admin, user.id(), "ORGANIZER").andExpect(status().isOk());

        // Task 2.6: token cũ (còn mang role CUSTOMER) chết NGAY, không đợi 15 phút
        mvc.perform(get("/api/v1/users/me").header("Authorization", user.bearer()))
                .andExpect(status().isUnauthorized());

        // Được NÂNG quyền nên refresh token vẫn còn: đổi lấy access token mới mang role mới
        String body = mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + user.refreshToken() + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String newToken = JsonPath.read(body, "$.accessToken");
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ORGANIZER"));
    }

    private ResultActions changeRole(TestUser caller, UUID targetId, String role) throws Exception {
        return mvc.perform(put("/api/v1/admin/users/{id}/role", targetId)
                .header("Authorization", caller.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"" + role + "\"}"));
    }

    /** Giải mã phần payload của JWT (không kiểm chữ ký, chỉ để đọc claim trong test). */
    private static List<String> rolesIn(String jwt) {
        String payload = new String(Base64.getUrlDecoder().decode(jwt.split("\\.")[1]), StandardCharsets.UTF_8);
        return JsonPath.read(payload, "$.roles");
    }
}