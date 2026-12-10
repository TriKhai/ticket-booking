package com.ticketbooking.event;


import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestAuth.class})
class OrganizerEventIntegrationTest {

    private static final String BASE = "/api/v1/organizer/events";

    @Autowired MockMvc mvc;
    @Autowired TestAuth auth;
    @Autowired JdbcTemplate jdbc;

    private TestUser organizer;
    private String venueId;

    @BeforeEach
    void setUp() throws Exception {
        organizer = auth.organizer();
        venueId = JsonPath.read(mvc.perform(post("/api/v1/admin/venues").header("Authorization", auth.admin().bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"SVĐ Mỹ Đình","address":"Lê Đức Thọ","city":"Hà Nội","capacity":40000}
                                """))
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    @Test
    void create_returnsDraftWithTicketTypes() throws Exception {
        create(organizer, eventJson("Đêm nhạc A", venueId, "[1,2]", ticketTypes()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.categories[0]").value("CONCERT"))
                .andExpect(jsonPath("$.venue.name").value("SVĐ Mỹ Đình"))
                .andExpect(jsonPath("$.ticketTypes.length()").value(2))
                .andExpect(jsonPath("$.ticketTypes[0].availableQuantity").value(100));
    }

    @Test
    void customer_isForbidden_notServerError() throws Exception {
        create(auth.customer(), eventJson("X", venueId, "[1]", ticketTypes()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void otherOrganizer_gets404_onEveryAction() throws Exception {
        String id = createdId(eventJson("Của A", venueId, "[1]", ticketTypes()));
        TestUser other = auth.organizer();

        mvc.perform(get(BASE + "/{id}", id).header("Authorization", other.bearer())).andExpect(status().isNotFound());
        mvc.perform(post(BASE + "/{id}/publish", id).header("Authorization", other.bearer())).andExpect(status().isNotFound());
        mvc.perform(post(BASE + "/{id}/cancel", id).header("Authorization", other.bearer())).andExpect(status().isNotFound());
        mvc.perform(put(BASE + "/{id}", id).header("Authorization", other.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(withVersion(eventJson("Cướp", venueId, "[1]", "[]"), 0)))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidInput_returnsFieldErrors() throws Exception {
        Instant now = Instant.now();
        String json = """
                {"title":"T","venueId":"%s","categoryIds":[1,2,3,4],
                 "startsAt":"%s","saleStartsAt":"%s","saleEndsAt":"%s"}
                """.formatted(venueId, now.plus(Duration.ofDays(10)), now.plus(Duration.ofDays(5)), now.plus(Duration.ofDays(1)));
        create(organizer, json)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.validTimeline").exists())
                .andExpect(jsonPath("$.errors.categoryIds").exists());
    }

    @Test
    void unknownVenueOrCategory_is400_notFkError500() throws Exception {
        create(organizer, eventJson("X", UUID.randomUUID().toString(), "[1]", "[]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REFERENCE"));
        create(organizer, eventJson("X", venueId, "[1,99]", "[]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REFERENCE"));
    }

    @Test
    void publish_requiresTicketTypes_andOnlyFromDraft() throws Exception {
        String empty = createdId(eventJson("Trống", venueId, "[1]", "[]"));
        action(empty, "publish").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_HAS_NO_TICKET_TYPES"));

        String id = createdId(eventJson("Đủ", venueId, "[1]", ticketTypes()));
        action(id, "publish").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED"));
        action(id, "publish").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
        action(id, "cancel").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void update_withStaleVersion_is409() throws Exception {
        String created = create(organizer, eventJson("V0", venueId, "[1]", ticketTypes()))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(created, "$.id");
        int version = JsonPath.read(created, "$.version");     // client luôn dùng version server trả về

        mvc.perform(put(BASE + "/{id}", id).header("Authorization", organizer.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(withVersion(eventJson("Sửa lần 1", venueId, "[2]", "[]"), version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Sửa lần 1"))
                .andExpect(jsonPath("$.categories[0]").value("FESTIVAL"))
                .andExpect(jsonPath("$.version").value(version + 1));

        // Một tab khác vẫn cầm bản cũ
        mvc.perform(put(BASE + "/{id}", id).header("Authorization", organizer.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(withVersion(eventJson("Sửa lần 2", venueId, "[1]", "[]"), version)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
    }

    @Test
    void changeQuantity_cannotGoBelowSold() throws Exception {
        String body = create(organizer, eventJson("Bán", venueId, "[1]", ticketTypes()))
                .andReturn().getResponse().getContentAsString();
        String eventId = JsonPath.read(body, "$.id");
        String vipId = JsonPath.read(body, "$.ticketTypes[1].id");   // VIP: 10 vé

        // Giả lập đã bán 8 vé VIP (Mốc 3 sẽ làm việc này bằng API đặt vé)
        jdbc.update("UPDATE ticket_types SET available_quantity = available_quantity - 8 WHERE id = ?::uuid", vipId);

        quantity(eventId, vipId, -3).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("QUANTITY_BELOW_SOLD"));
        quantity(eventId, vipId, -2).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalQuantity").value(8))
                .andExpect(jsonPath("$.availableQuantity").value(0));
        quantity(eventId, vipId, 5).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalQuantity").value(13))
                .andExpect(jsonPath("$.availableQuantity").value(5));
    }

    @Test
    void duplicateTicketTypeName_is409() throws Exception {
        create(organizer, eventJson("Trùng", venueId, "[1]", """
                [{"name":"VIP","price":1,"totalQuantity":1,"maxPerOrder":1},
                 {"name":"vip ","price":2,"totalQuantity":1,"maxPerOrder":1}]"""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TICKET_TYPE_NAME_DUPLICATED"));
    }

    @Test
    void myEvents_isPaged_andOnlyMine() throws Exception {
        for (int i = 0; i < 3; i++) {
            createdId(eventJson("Của tôi " + i, venueId, "[1]", "[]"));
        }
        create(auth.organizer(), eventJson("Của người khác", venueId, "[1]", "[]"));

        String body = mvc.perform(get(BASE + "?page=0&size=2").header("Authorization", organizer.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].venueName").value("SVĐ Mỹ Đình"))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("Của người khác");
    }

    // ---------------- helpers ----------------

    private ResultActions create(TestUser user, String json) throws Exception {
        return mvc.perform(post(BASE).header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private String createdId(String json) throws Exception {
        return JsonPath.read(create(organizer, json).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions action(String id, String name) throws Exception {
        return mvc.perform(post(BASE + "/{id}/" + name, id).header("Authorization", organizer.bearer()));
    }

    private ResultActions quantity(String eventId, String ticketTypeId, int delta) throws Exception {
        return mvc.perform(patch(BASE + "/{id}/ticket-types/{tt}/quantity", eventId, ticketTypeId)
                .header("Authorization", organizer.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"delta\":" + delta + "}"));
    }

    private static String ticketTypes() {
        return """
                [{"name":"Thường","price":500000,"totalQuantity":100,"maxPerOrder":4},
                 {"name":"VIP","price":2000000,"totalQuantity":10,"maxPerOrder":2}]""";
    }

    private static String eventJson(String title, String venueId, String categoryIds, String ticketTypes) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        return """
                {"title":"%s","description":"Mô tả","venueId":"%s","categoryIds":%s,
                 "startsAt":"%s","saleStartsAt":"%s","saleEndsAt":"%s","ticketTypes":%s}
                """.formatted(title, venueId, categoryIds, now.plus(Duration.ofDays(30)),
                now.plus(Duration.ofDays(1)), now.plus(Duration.ofDays(29)), ticketTypes);
    }

    private static String withVersion(String json, long version) {
        return json.replaceFirst("\\{", "{\"version\":" + version + ",");
    }
}