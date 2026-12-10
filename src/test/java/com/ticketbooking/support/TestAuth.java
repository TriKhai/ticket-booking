package com.ticketbooking.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Helper cho integration test: tạo user với role mong muốn và lấy access token.
 * Dùng: @Import({TestcontainersConfiguration.class, TestAuth.class}) rồi @Autowired TestAuth auth.
 * Cố ý KHÔNG gắn @Component: xem giải thích trong hướng dẫn Mục 0.
 */
public class TestAuth {

    public static final String PASSWORD = "password123";

    private final MockMvc mvc;
    private final JdbcTemplate jdbc;

    public TestAuth(MockMvc mvc, JdbcTemplate jdbc) {
        this.mvc = mvc;
        this.jdbc = jdbc;
    }

    /** Thông tin một user đã tạo xong, kèm access token đang mang đúng role. */
    public record TestUser(UUID id, String email, String accessToken, String refreshToken) {
        public String bearer() {
            return "Bearer " + accessToken;
        }
    }

    public TestUser customer() throws Exception {
        return register(uniqueEmail());
    }

    public TestUser organizer() throws Exception {
        return withRole("ORGANIZER");
    }

    public TestUser admin() throws Exception {
        return withRole("ADMIN");
    }

    public TestUser staff() throws Exception {
        return withRole("STAFF");
    }

    /** API đăng ký luôn tạo CUSTOMER, nên đổi role thẳng trong DB rồi đăng nhập lại để JWT mang role mới. */
    private TestUser withRole(String role) throws Exception {
        TestUser user = register(uniqueEmail());
        int updated = jdbc.update("UPDATE users SET role = ? WHERE id = ?", role, user.id());
        if (updated != 1) {
            throw new IllegalStateException("Không cập nhật được role cho " + user.email());
        }
        return login(user.email());
    }

    public TestUser register(String email) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s","fullName":"Test User"}
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return toUser(email, body);
    }

    public TestUser login(String email) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return toUser(email, body);
    }

    private TestUser toUser(String email, String body) {
        UUID id = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", UUID.class, email);
        return new TestUser(id, email, JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.refreshToken"));
    }

    public static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }
}