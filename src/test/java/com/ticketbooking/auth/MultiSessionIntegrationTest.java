package com.ticketbooking.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ticketbooking.TestcontainersConfiguration;
import com.ticketbooking.support.TestAuth;
import com.ticketbooking.support.TestAuth.TestUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Cấu hình khác → Spring tạo context RIÊNG cho class này (chậm hơn), nên gom các test tắt cờ vào một chỗ. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = "app.auth.single-session=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestAuth.class})
class MultiSessionIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestAuth auth;

    @Test
    void flagOff_bothDevicesStayLoggedIn() throws Exception {
        String email = TestAuth.uniqueEmail();
        auth.register(email);
        TestUser deviceA = auth.login(email);
        TestUser deviceB = auth.login(email);

        mvc.perform(get("/api/v1/users/me").header("Authorization", deviceA.bearer())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/users/me").header("Authorization", deviceB.bearer())).andExpect(status().isOk());
    }
}