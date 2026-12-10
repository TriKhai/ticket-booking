package com.ticketbooking.event;


import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ticketbooking.TestcontainersConfiguration;
import com.ticketbooking.support.TestAuth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestAuth.class})
class CatalogIntegrationTest {

    private static final String VENUE = """
            {"name":"Nhà hát Lớn","address":"1 Tràng Tiền","city":"Hà Nội","capacity":600}
            """;

    @Autowired MockMvc mvc;
    @Autowired TestAuth auth;

    @Test
    void categories_arePublic_andSeededByMigration() throws Exception {
        mvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                // >= 5 chứ không == 5: test khác (CatalogAdminIntegrationTest) có thể thêm thể loại vào cùng DB
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(5)))
                .andExpect(jsonPath("$[0].code").value("CONCERT"));
    }

    @Test
    void onlyAdmin_canCreateVenue_andEveryoneCanList() throws Exception {
        mvc.perform(post("/api/v1/admin/venues").header("Authorization", auth.organizer().bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(VENUE))
                .andExpect(status().isForbidden());

        String body = mvc.perform(post("/api/v1/admin/venues").header("Authorization", auth.admin().bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(VENUE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.city").value("Hà Nội"))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");

        // GET /venues giờ trả trang {content, ...}; DB dùng chung nhiều địa điểm nên lọc theo id cho chắc
        mvc.perform(get("/api/v1/venues/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Nhà hát Lớn"));
        mvc.perform(get("/api/v1/venues").param("q", "Nhà hát Lớn").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == '%s')]".formatted(id)).exists());
    }

    @Test
    void updateVenue_andValidation() throws Exception {
        String admin = auth.admin().bearer();
        String id = JsonPath.read(mvc.perform(post("/api/v1/admin/venues").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(VENUE))
                .andReturn().getResponse().getContentAsString(), "$.id");

        mvc.perform(put("/api/v1/admin/venues/{id}", id).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Nhà hát Lớn HN","address":"1 Tràng Tiền","city":"Hà Nội","capacity":650}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capacity").value(650));

        mvc.perform(post("/api/v1/admin/venues").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"","address":"x","city":"y","capacity":0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.capacity").exists());
    }
}