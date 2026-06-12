package com.atguigu.hllai.service;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

class VisitorSessionResolverTest {

    private static final String CLIENT_VISITOR_HEADER = "X-Visitor-Id";

    private final VisitorSessionResolver resolver = new VisitorSessionResolver();

    @Test
    void cookieTakesPrecedenceOverClientSuppliedVisitorHeader() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(CLIENT_VISITOR_HEADER, "shared-header-id");
        request.setCookies(new Cookie(VisitorSessionResolver.VISITOR_COOKIE, "cookie-visitor-id"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        String visitorId = resolver.resolveVisitorId(request, response);

        assertEquals("cookie-visitor-id", visitorId);
    }

    @Test
    void doesNotUseClientSuppliedVisitorHeaderAsIdentity() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(CLIENT_VISITOR_HEADER, "shared-header-id");
        MockHttpServletResponse response = new MockHttpServletResponse();

        String visitorId = resolver.resolveVisitorId(request, response);

        assertNotEquals("shared-header-id", visitorId);
        assertTrue(response.getHeader("Set-Cookie").contains(VisitorSessionResolver.VISITOR_COOKIE + "=" + visitorId));
    }
}
