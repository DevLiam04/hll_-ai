package com.atguigu.hllai.service;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Arrays;
import java.util.UUID;

@Component
public class VisitorSessionResolver {
    public static final String VISITOR_COOKIE = "hll_ai_visitor_id";

    public String resolveVisitorId(HttpServletRequest request, HttpServletResponse response) {
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            String cookieVisitorId = Arrays.stream(cookies)
                    .filter(cookie -> VISITOR_COOKIE.equals(cookie.getName()))
                    .map(Cookie::getValue)
                    .map(VisitorSessionResolver::normalize)
                    .filter(value -> value != null)
                    .findFirst()
                    .orElse(null);
            if (cookieVisitorId != null) {
                return cookieVisitorId;
            }
        }

        String visitorId = UUID.randomUUID().toString();
        response.addHeader("Set-Cookie", ResponseCookie.from(VISITOR_COOKIE, visitorId)
                .httpOnly(true)
                .path("/")
                .sameSite("Lax")
                .maxAge(Duration.ofDays(30))
                .build()
                .toString());
        return visitorId;
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
