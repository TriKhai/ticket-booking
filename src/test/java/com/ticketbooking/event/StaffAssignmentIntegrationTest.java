package com.ticketbooking.event;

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
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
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
class StaffAssignmentIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestAuth auth;
    @Autowired EventAccessService access;

    private TestUser organizer;
    private String eventId;

    @BeforeEach
    void setUp() throws Exception {
        organizer = auth.organizer();
        String venueId = JsonPath.read(mvc.perform(post("/api/v1/admin/venues").header("Authorization", auth.admin().bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Cung Thể thao\",\"address\":\"x\",\"city\":\"Hà Nội\"}"))
                .andReturn().getResponse().getContentAsString(), "$.id");
        Instant base = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        eventId = JsonPath.read(mvc.perform(post("/api/v1/organizer/events").header("Authorization", organizer.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Giải bóng rổ","venueId":"%s","categoryIds":[4],"startsAt":"%s",
                                 "saleStartsAt":"%s","saleEndsAt":"%s"}
                                """.formatted(venueId, base.plus(Duration.ofDays(30)), base.plus(Duration.ofDays(1)),
                                base.plus(Duration.ofDays(29)))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    @Test
    void replace_addsAndRemovesOnlyTheDifference() throws Exception {
        TestUser s1 = auth.staff(), s2 = auth.staff(), s3 = auth.staff();

        String first = assign(organizer, s1, s2).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        List<String> s1AssignedAt = JsonPath.read(first, "$[?(@.userId == '%s')].assignedAt".formatted(s1.id()));

        Thread.sleep(5);   // để assigned_at của lần gán sau chắc chắn khác
        String second = assign(organizer, s1, s3).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn().getResponse().getContentAsString();

        List<String> ids = JsonPath.read(second, "$[*].userId");
        assertThat(ids).containsExactlyInAnyOrder(s1.id().toString(), s3.id().toString());
        // s1 giữ nguyên dòng cũ: không bị xoá rồi chèn lại
        List<String> s1AssignedAtAfter = JsonPath.read(second, "$[?(@.userId == '%s')].assignedAt".formatted(s1.id()));
        assertThat(s1AssignedAtAfter).isEqualTo(s1AssignedAt);

        assign(organizer).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void onlyStaffCanBeAssigned() throws Exception {
        assign(organizer, auth.customer()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_STAFF"));
        mvc.perform(put("/api/v1/organizer/events/{id}/staff", eventId).header("Authorization", organizer.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[\"" + UUID.randomUUID() + "\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REFERENCE"));
    }

    @Test
    void otherOrganizer_cannotSeeOrChangeStaff() throws Exception {
        TestUser other = auth.organizer();
        mvc.perform(get("/api/v1/organizer/events/{id}/staff", eventId).header("Authorization", other.bearer()))
                .andExpect(status().isNotFound());
        assign(other, auth.staff()).andExpect(status().isNotFound());
    }

    @Test
    void staff_seesOnlyAssignedEvents() throws Exception {
        TestUser assigned = auth.staff(), notAssigned = auth.staff();
        assign(organizer, assigned).andExpect(status().isOk());

        mvc.perform(get("/api/v1/staff/events").header("Authorization", assigned.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(eventId))
                .andExpect(jsonPath("$[0].venueName").value("Cung Thể thao"));
        mvc.perform(get("/api/v1/staff/events").header("Authorization", notAssigned.bearer()))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/staff/events").header("Authorization", auth.customer().bearer()))
                .andExpect(status().isForbidden());
    }

    @Test
    void canScanTickets_forTask52() throws Exception {
        TestUser assigned = auth.staff(), removed = auth.staff(), stranger = auth.staff();
        assign(organizer, assigned, removed);
        assign(organizer, assigned);                              // bỏ "removed" khỏi danh sách
        UUID event = UUID.fromString(eventId);

        assertThat(access.canScanTickets(event, organizer.id())).isTrue();
        assertThat(access.canScanTickets(event, assigned.id())).isTrue();
        assertThat(access.canScanTickets(event, removed.id())).isFalse();
        assertThat(access.canScanTickets(event, stranger.id())).isFalse();
        assertThat(access.canScanTickets(event, auth.organizer().id())).isFalse();   // organizer khác
    }

    private ResultActions assign(TestUser caller, TestUser... staff) throws Exception {
        String ids = String.join(",", java.util.Arrays.stream(staff).map(s -> "\"" + s.id() + "\"").toList());
        return mvc.perform(put("/api/v1/organizer/events/{id}/staff", eventId).header("Authorization", caller.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"userIds\":[" + ids + "]}"));
    }
}