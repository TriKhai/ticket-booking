package com.ticketbooking.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ticketbooking.TestcontainersConfiguration;
import com.ticketbooking.support.TestAuth;
import com.ticketbooking.support.TestAuth.TestUser;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestAuth.class})
class SingleSessionIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestAuth auth;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtEncoder encoder;

    @Test
    void loginOnSecondDevice_kicksFirstDeviceOut() throws Exception {
        String email = TestAuth.uniqueEmail();
        auth.register(email);
        TestUser deviceA = auth.login(email);
        TestUser deviceB = auth.login(email);

        me(deviceA.accessToken()).andExpect(status().isUnauthorized())
                // Spring không gửi mô tả chi tiết cho client, chỉ báo chung "invalid_token"
                .andExpect(header().string("WWW-Authenticate", Matchers.containsString("invalid_token")));
        me(deviceB.accessToken()).andExpect(status().isOk());

        refresh(deviceA.refreshToken()).andExpect(status().isUnauthorized());
        // Máy A cố refresh KHÔNG được làm máy B mất phiên
        refresh(deviceB.refreshToken()).andExpect(status().isOk());
    }

    @Test
    void refresh_keepsTheSameSessionAlive() throws Exception {
        TestUser user = auth.customer();
        refresh(user.refreshToken()).andExpect(status().isOk());
        me(user.accessToken()).andExpect(status().isOk());     // refresh không tăng version: token cũ vẫn chạy tới khi hết hạn
    }

    @Test
    void disabledUser_isRejectedImmediately() throws Exception {
        TestUser user = auth.customer();
        jdbc.update("UPDATE users SET enabled = false WHERE id = ?", user.id());
        me(user.accessToken()).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenWithoutTv_isRejected() throws Exception {
        TestUser user = auth.customer();
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("ticket-booking").subject(user.id().toString())
                .issuedAt(now).expiresAt(now.plusSeconds(600)).claim("roles", List.of("CUSTOMER")).build();
        String legacy = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        me(legacy).andExpect(status().isUnauthorized());
    }

    @Test
    void publicEndpoint_stillWorksWithoutToken() throws Exception {
        mvc.perform(get("/api/v1/categories")).andExpect(status().isOk());
    }

    private ResultActions me(String accessToken) throws Exception {
        return mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + accessToken));
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\"}"));
    }
}