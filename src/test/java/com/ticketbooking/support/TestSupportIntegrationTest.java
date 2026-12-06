package com.ticketbooking.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ticketbooking.TestcontainersConfiguration;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Kiểm chính các helper của Mục 0: TestAuth tạo đúng role, MutableClock thay được Clock của app. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestAuth.class, MutableClockConfig.class})
class TestSupportIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestAuth auth;
    @Autowired Clock clock;
    @Autowired MutableClock mutableClock;

    @Test
    void organizer_tokenCarriesOrganizerRole() throws Exception {
        TestAuth.TestUser organizer = auth.organizer();

        mvc.perform(get("/api/v1/users/me").header("Authorization", organizer.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ORGANIZER"));
    }

    @Test
    void admin_canPassAdminRule_customerCannot() throws Exception {
        // URL không tồn tại: ADMIN qua được lớp phân quyền nên nhận 404, CUSTOMER bị chặn 403
        mvc.perform(get("/api/v1/admin/anything").header("Authorization", auth.admin().bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/admin/anything").header("Authorization", auth.customer().bearer()))
                .andExpect(status().isForbidden());
    }

    @Test
    void appUsesMutableClock() {
        assertThat(clock).isSameAs(mutableClock);      // bean Clock của app chính là MutableClock
        Instant before = clock.instant();
        mutableClock.advance(Duration.ofMinutes(10));
        assertThat(clock.instant()).isEqualTo(before.plus(Duration.ofMinutes(10)));
    }
}