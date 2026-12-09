package com.ticketbooking.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Tạo địa điểm / sự kiện qua API thật cho integration test (không chèn thẳng DB → đi qua đủ validate).
 * Dùng: new TestEvents(mvc).venue(adminBearer) ...
 */
public class TestEvents {

    private final MockMvc mvc;

    public TestEvents(MockMvc mvc) {
        this.mvc = mvc;
    }

    public String venue(String adminBearer, String name) throws Exception {
        return JsonPath.read(mvc.perform(post("/api/v1/admin/venues").header("Authorization", adminBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","address":"1 Test","city":"Hà Nội","capacity":500}
                                """.formatted(name)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    /** Body tạo/sửa event: mở bán sau 1 ngày (publish được, vẫn còn sửa được), diễn ra sau 30 ngày. */
    public static String eventJson(String title, String venueId, String categoryIds, String ticketTypes) {
        Instant base = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        return """
                {"title":"%s","venueId":"%s","categoryIds":%s,"startsAt":"%s",
                 "saleStartsAt":"%s","saleEndsAt":"%s","ticketTypes":%s}
                """.formatted(title, venueId, categoryIds, base.plus(Duration.ofDays(30)),
                base.plus(Duration.ofDays(1)), base.plus(Duration.ofDays(29)), ticketTypes);
    }

    public static final String TWO_TYPES = """
            [{"name":"VIP","price":1500000,"totalQuantity":100,"maxPerOrder":4},
             {"name":"Thường","price":500000,"totalQuantity":200,"maxPerOrder":4}]""";

    public static final String ONE_TYPE = """
            [{"name":"Thường","price":500000,"totalQuantity":200,"maxPerOrder":4}]""";

    /** Tạo event DRAFT, trả về toàn bộ JSON response (để lấy id, ticketTypes[].id, version). */
    public String create(String organizerBearer, String json) throws Exception {
        return mvc.perform(post("/api/v1/organizer/events").header("Authorization", organizerBearer)
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    public void publish(String organizerBearer, String eventId) throws Exception {
        mvc.perform(post("/api/v1/organizer/events/{id}/publish", eventId).header("Authorization", organizerBearer))
                .andExpect(status().isOk());
    }
}
