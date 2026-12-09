package com.ticketbooking.event;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Bổ sung Mốc 2 – organizer: tìm STAFF, lọc sự kiện, sửa/xoá hạng vé, xoá DRAFT; STAFF xem chi tiết event được giao. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestAuth.class})
class OrganizerExtrasIntegrationTest {

    private static final String BASE = "/api/v1/organizer/events";

    @Autowired MockMvc mvc;
    @Autowired TestAuth auth;
    @Autowired JdbcTemplate jdbc;

    private TestEvents events;
    private TestUser organizer;
    private String venueId;

    @BeforeEach
    void setUp() throws Exception {
        events = new TestEvents(mvc);
        organizer = auth.organizer();
        venueId = events.venue(auth.admin().bearer(), "Cung Thể thao Quần Ngựa");
    }

    @Test
    void staffCandidates_onlyEnabledStaff_matchingKeyword() throws Exception {
        TestUser staff = auth.staff();
        TestUser customer = auth.customer();
        TestUser lockedStaff = auth.staff();
        jdbc.update("UPDATE users SET enabled = false WHERE id = ?", lockedStaff.id());

        mvc.perform(get("/api/v1/organizer/staff").param("q", staff.email()).header("Authorization", organizer.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].userId").value(staff.id().toString()))
                .andExpect(jsonPath("$[0].email").value(staff.email()));
        mvc.perform(get("/api/v1/organizer/staff").param("q", customer.email()).header("Authorization", organizer.bearer()))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/organizer/staff").param("q", lockedStaff.email()).header("Authorization", organizer.bearer()))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/organizer/staff").header("Authorization", customer.bearer()))
                .andExpect(status().isForbidden());
    }

    @Test
    void myEvents_filterByStatusAndKeyword() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String draft = JsonPath.read(events.create(organizer.bearer(),
                TestEvents.eventJson("Nháp " + tag, venueId, "[1]", TestEvents.ONE_TYPE)), "$.id");
        String published = JsonPath.read(events.create(organizer.bearer(),
                TestEvents.eventJson("Đã công bố " + tag, venueId, "[1]", TestEvents.ONE_TYPE)), "$.id");
        events.publish(organizer.bearer(), published);

        mvc.perform(get(BASE).param("status", "PUBLISHED").param("q", tag).header("Authorization", organizer.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(published));
        mvc.perform(get(BASE).param("status", "DRAFT").param("q", tag).header("Authorization", organizer.bearer()))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(draft));
        // Organizer khác dùng cùng từ khoá không thấy gì
        mvc.perform(get(BASE).param("q", tag).header("Authorization", auth.organizer().bearer()))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void updateTicketType_renamePriceLimit_rejectsDuplicateName() throws Exception {
        String created = events.create(organizer.bearer(), TestEvents.eventJson("Sửa hạng vé", venueId, "[1]", TestEvents.TWO_TYPES));
        String eventId = JsonPath.read(created, "$.id");
        String normalId = typeId(created, "Thường");

        updateType(eventId, normalId, "{\"name\":\"vip\",\"price\":1,\"maxPerOrder\":1}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TICKET_TYPE_NAME_DUPLICATED"));
        updateType(eventId, normalId, "{\"name\":\"Phổ thông\",\"price\":450000,\"maxPerOrder\":6}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Phổ thông"))
                .andExpect(jsonPath("$.price").value(450000))
                .andExpect(jsonPath("$.maxPerOrder").value(6))
                .andExpect(jsonPath("$.totalQuantity").value(200));            // số lượng không đổi qua API này
        updateType(UUID.randomUUID().toString(), normalId, "{\"name\":\"X\",\"price\":1,\"maxPerOrder\":1}")
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteTicketType_rules() throws Exception {
        String created = events.create(organizer.bearer(), TestEvents.eventJson("Xoá hạng vé", venueId, "[1]", TestEvents.TWO_TYPES));
        String eventId = JsonPath.read(created, "$.id");
        String vipId = typeId(created, "VIP");
        String normalId = typeId(created, "Thường");

        // Có người đã giữ/mua vé (giả lập: available < total) → không xoá được
        jdbc.update("UPDATE ticket_types SET available_quantity = available_quantity - 1 WHERE id = ?::uuid", vipId);
        deleteType(eventId, vipId).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TICKET_TYPE_IN_USE"));

        deleteType(eventId, normalId).andExpect(status().isNoContent());
        mvc.perform(get(BASE + "/{id}", eventId).header("Authorization", organizer.bearer()))
                .andExpect(jsonPath("$.ticketTypes.length()").value(1));

        // Event đã công bố: không xoá được hạng vé cuối cùng
        String published = events.create(organizer.bearer(), TestEvents.eventJson("Một hạng", venueId, "[1]", TestEvents.ONE_TYPE));
        String publishedId = JsonPath.read(published, "$.id");
        events.publish(organizer.bearer(), publishedId);
        deleteType(publishedId, JsonPath.read(published, "$.ticketTypes[0].id"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_HAS_NO_TICKET_TYPES"));
    }

    @Test
    void deleteEvent_onlyDraft_onlyOwner() throws Exception {
        String draft = JsonPath.read(events.create(organizer.bearer(),
                TestEvents.eventJson("Xoá nháp", venueId, "[1,2]", TestEvents.TWO_TYPES)), "$.id");
        mvc.perform(delete(BASE + "/{id}", draft).header("Authorization", auth.organizer().bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(delete(BASE + "/{id}", draft).header("Authorization", organizer.bearer()))
                .andExpect(status().isNoContent());
        mvc.perform(get(BASE + "/{id}", draft).header("Authorization", organizer.bearer()))
                .andExpect(status().isNotFound());

        String published = JsonPath.read(events.create(organizer.bearer(),
                TestEvents.eventJson("Không xoá", venueId, "[1]", TestEvents.ONE_TYPE)), "$.id");
        events.publish(organizer.bearer(), published);
        mvc.perform(delete(BASE + "/{id}", published).header("Authorization", organizer.bearer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_NOT_EDITABLE"));
    }

    @Test
    void staffSeesDetailOfAssignedEventOnly() throws Exception {
        String eventId = JsonPath.read(events.create(organizer.bearer(),
                TestEvents.eventJson("Giao cho staff", venueId, "[1]", TestEvents.TWO_TYPES)), "$.id");
        TestUser assigned = auth.staff(), other = auth.staff();
        mvc.perform(put(BASE + "/{id}/staff", eventId).header("Authorization", organizer.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[\"" + assigned.id() + "\"]}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/staff/events/{id}", eventId).header("Authorization", assigned.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Giao cho staff"))
                .andExpect(jsonPath("$.venue.name").value("Cung Thể thao Quần Ngựa"))
                .andExpect(jsonPath("$.ticketTypes.length()").value(2));
        mvc.perform(get("/api/v1/staff/events/{id}", eventId).header("Authorization", other.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/staff/events/{id}", eventId).header("Authorization", auth.customer().bearer()))
                .andExpect(status().isForbidden());
    }

    private static String typeId(String eventJson, String name) {
        java.util.List<String> ids = JsonPath.read(eventJson, "$.ticketTypes[?(@.name == '%s')].id".formatted(name));
        return ids.get(0);
    }

    private ResultActions updateType(String eventId, String typeId, String json) throws Exception {
        return mvc.perform(put(BASE + "/{id}/ticket-types/{tt}", eventId, typeId).header("Authorization", organizer.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions deleteType(String eventId, String typeId) throws Exception {
        return mvc.perform(delete(BASE + "/{id}/ticket-types/{tt}", eventId, typeId).header("Authorization", organizer.bearer()));
    }
}
