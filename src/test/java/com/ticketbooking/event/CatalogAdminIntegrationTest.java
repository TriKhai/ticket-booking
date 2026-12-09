package com.ticketbooking.event;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ticketbooking.TestcontainersConfiguration;
import com.ticketbooking.support.TestAuth;
import com.ticketbooking.support.TestAuth.TestUser;
import com.ticketbooking.support.TestEvents;
import java.util.Locale;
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

/** Bổ sung Mốc 2 – admin quản lý địa điểm (phân trang, ẩn, xoá) và thể loại (thêm, sửa tên, ẩn). */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestAuth.class})
class CatalogAdminIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestAuth auth;

    private TestEvents events;
    private TestUser admin;
    private TestUser organizer;

    @BeforeEach
    void setUp() throws Exception {
        events = new TestEvents(mvc);
        admin = auth.admin();
        organizer = auth.organizer();
    }

    @Test
    void hiddenVenue_disappearsFromPublic_cannotBeUsedForNewEvents_butOldEventsKeepIt() throws Exception {
        String name = "Ẩn-" + UUID.randomUUID();
        String venueId = events.venue(admin.bearer(), name);
        String created = events.create(organizer.bearer(), TestEvents.eventJson("Có trước", venueId, "[1]", "[]"));

        setActive("/api/v1/admin/venues/{id}/active", venueId, false)
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));

        mvc.perform(get("/api/v1/venues/{id}", venueId)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/venues").param("q", name)).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/admin/venues").param("q", name).param("active", "false")
                        .header("Authorization", admin.bearer()))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/v1/admin/venues/{id}", venueId).header("Authorization", admin.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));

        // Sự kiện MỚI không chọn được địa điểm đã ẩn
        mvc.perform(post("/api/v1/organizer/events").header("Authorization", organizer.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestEvents.eventJson("Mới", venueId, "[1]", "[]")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REFERENCE"));

        // Sự kiện CŨ vẫn sửa được nếu giữ nguyên địa điểm
        String eventId = JsonPath.read(created, "$.id");
        int version = JsonPath.read(created, "$.version");
        String body = TestEvents.eventJson("Có trước (sửa)", venueId, "[1]", "[]").trim();
        body = body.substring(0, body.length() - 1) + ",\"version\":" + version + "}";
        mvc.perform(put("/api/v1/organizer/events/{id}", eventId).header("Authorization", organizer.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Có trước (sửa)"));
    }

    @Test
    void deleteVenue_onlyWhenNoEvent() throws Exception {
        String unused = events.venue(admin.bearer(), "Nhập nhầm");
        mvc.perform(delete("/api/v1/admin/venues/{id}", unused).header("Authorization", admin.bearer()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/admin/venues/{id}", unused).header("Authorization", admin.bearer()))
                .andExpect(status().isNotFound());

        String used = events.venue(admin.bearer(), "Đang dùng");
        events.create(organizer.bearer(), TestEvents.eventJson("Dùng địa điểm", used, "[1]", "[]"));
        mvc.perform(delete("/api/v1/admin/venues/{id}", used).header("Authorization", admin.bearer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VENUE_IN_USE"));
    }

    @Test
    void publicVenues_arePagedAndFilteredByCity() throws Exception {
        String name = "Phân-trang-" + UUID.randomUUID();
        events.venue(admin.bearer(), name);
        mvc.perform(get("/api/v1/venues").param("q", name).param("city", "hà nội"))     // city không phân biệt hoa thường
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value(name))
                .andExpect(jsonPath("$.page").value(0));
        mvc.perform(get("/api/v1/venues").param("q", name).param("city", "Đà Nẵng"))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void categories_createRenameHide() throws Exception {
        String code = "TEST_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT).replace('-', '_');
        String created = mvc.perform(post("/api/v1/admin/categories").header("Authorization", admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"%s\",\"name\":\"Hài độc thoại\"}".formatted(code)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.active").value(true))
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(created, "$.id");

        mvc.perform(post("/api/v1/admin/categories").header("Authorization", admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"%s\",\"name\":\"Trùng\"}".formatted(code)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CATEGORY_CODE_DUPLICATED"));
        mvc.perform(post("/api/v1/admin/categories").header("Authorization", admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"chu thuong\",\"name\":\"X\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.code").exists());

        mvc.perform(put("/api/v1/admin/categories/{id}", id).header("Authorization", admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Stand-up comedy\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Stand-up comedy"))
                .andExpect(jsonPath("$.code").value(code));

        mvc.perform(get("/api/v1/categories")).andExpect(jsonPath("$[?(@.code == '%s')]".formatted(code)).exists());
        setActive("/api/v1/admin/categories/{id}/active", String.valueOf(id), false).andExpect(status().isOk());
        mvc.perform(get("/api/v1/categories")).andExpect(jsonPath("$[?(@.code == '%s')]".formatted(code)).doesNotExist());
        mvc.perform(get("/api/v1/admin/categories").header("Authorization", admin.bearer()))
                .andExpect(jsonPath("$[?(@.code == '%s')].active".formatted(code)).value(false));

        String venueId = events.venue(admin.bearer(), "Cho thể loại");
        mvc.perform(post("/api/v1/organizer/events").header("Authorization", organizer.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestEvents.eventJson("Thể loại ẩn", venueId, "[" + id + "]", "[]")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REFERENCE"));
    }

    private ResultActions setActive(String path, String id, boolean active) throws Exception {
        return mvc.perform(put(path, id).header("Authorization", admin.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"active\":" + active + "}"));
    }
}
