package com.ticketbooking.common.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandler;

/** 403 ở tầng URL (vd. CUSTOMER gọi /admin/**) cũng có body ProblemDetail + code FORBIDDEN như 403 từ @PreAuthorize. */
class ProblemAccessDeniedHandler implements AccessDeniedHandler {

    private final BearerTokenAccessDeniedHandler delegate = new BearerTokenAccessDeniedHandler();

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex)
            throws IOException {
        delegate.handle(request, response, ex);
        ProblemJson.write(request, response, HttpServletResponse.SC_FORBIDDEN, "Forbidden", "FORBIDDEN",
                "Không có quyền thực hiện");
    }
}
