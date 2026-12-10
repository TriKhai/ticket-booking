package com.ticketbooking.event;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ticketbooking.TestcontainersConfiguration;
import com.ticketbooking.support.TestAuth;
import com.ticketbooking.support.TestAuth.TestUser;
import com.ticketbooking.support.TestEvents;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Bổ sung Mốc 2 – admin xem mọi sự kiện (cả DRAFT), xem chi tiết kèm organizer, buộc huỷ. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestAuth.class})
class AdminEventIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestAuth auth;

    private TestEvents events;
    private TestUser admin;
    private TestUser organizer;
    private String venueId;

    @BeforeEach
    void setUp() throws Exception {
        events = new TestEvents(mvc);
        admin = auth.admin();
        organizer = auth.organizer();
        venueId = events.venue(admin.bearer(), "Nhà văn hoá Thanh Niên");
    }

    @Test
    void adminSeesDraftsOfAnyOrganizer_withOrganizerInfo() throws Exception {
        String title = "Admin-thấy-" + UUID.randomUUID();
        String id = JsonPath.read(events.create(organizer.bearer(),
                TestEvents.eventJson(title, venueId, "[1]", TestEvents.ONE_TYPE)), "$.id");

        mvc.perform(get("/api/v1/admin/events").param("q", title).param("status", "DRAFT")
                        .header("Authorization", admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(id))
                .andExpect(jsonPath("$.content[0].venueName").value("Nhà văn hoá Thanh Niên"))
                .andExpect(jsonPath("$.content[0].organizer.email").value(organizer.email()));

        mvc.perform(get("/api/v1/admin/events").param("q", title).param("status", "PUBLISHED")
                        .header("Authorization", admin.bearer()))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/admin/events").param("organizerId", organizer.id().toString())
                        .header("Authorization", admin.bearer()))
                .andExpect(jsonPath("$.content[?(@.id == '%s')]".formatted(id)).exists());

        mvc.perform(get("/api/v1/admin/events/{id}", id).header("Authorization", admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.event.status").value("DRAFT"))
                .andExpect(jsonPath("$.event.ticketTypes.length()").value(1))
                .andExpect(jsonPath("$.organizer.id").value(organizer.id().toString()));
    }

    @Test
    void adminForceCancel_withoutOwnership_andOnlyOnce() throws Exception {
        String id = JsonPath.read(events.create(organizer.bearer(),
                TestEvents.eventJson("Vi phạm", venueId, "[1]", TestEvents.ONE_TYPE)), "$.id");

        mvc.perform(post("/api/v1/admin/events/{id}/cancel", id).header("Authorization", admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.event.status").value("CANCELLED"));
        mvc.perform(post("/api/v1/admin/events/{id}/cancel", id).header("Authorization", admin.bearer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
    }

    @Test
    void organizerCannotUseAdminApi_andUnknownIdIs404() throws Exception {
        mvc.perform(get("/api/v1/admin/events").header("Authorization", organizer.bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/events/{id}", UUID.randomUUID()).header("Authorization", admin.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/admin/events").param("status", "KHONG_CO").header("Authorization", admin.bearer()))
                .andExpect(status().isBadRequest());
    }
}
