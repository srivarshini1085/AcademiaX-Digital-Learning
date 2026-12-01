package com.academiax.enrollment.security;

import com.academiax.enrollment.exception.UnauthorizedException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.crypto.SecretKey;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Set<String> USER_ROLES = Set.of("STUDENT", "INSTRUCTOR", "ADMIN");
    private final ApiErrorSecurityHandler apiErrorSecurityHandler;

    @Value("${jwt.secret:}")
    private String jwtSecret;
    @Value("${jwt.issuer:academiax-auth-service}")
    private String issuer;
    @Value("${jwt.audience:academiax-api}")
    private String audience;
    @Value("${internal.token:}")
    private String internalToken;

    private SecretKey signingKey;

    @PostConstruct
    void validateConfiguration() {
        if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 bytes.");
        }
        if (internalToken == null || internalToken.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("INTERNAL_TOKEN must be at least 32 bytes.");
        }
        signingKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Authentication existing = SecurityContextHolder.getContext().getAuthentication();
        if (existing != null && existing.isAuthenticated() && !"anonymousUser".equals(existing.getPrincipal())) {
            filterChain.doFilter(request, response);
            return;
        }

        if (isInternalRequest(request) && matchesInternalToken(request.getHeader("X-Internal-Token"))) {
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken("internal", null,
                            List.of(new SimpleGrantedAuthority("ROLE_INTERNAL")));
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
            filterChain.doFilter(withIdentityHeaders(request, Map.of()), response);
            return;
        }

        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            Claims claims = parseAccessToken(header.substring(7).trim());
            String role = claims.get("role", String.class);
            Long userId = Long.valueOf(String.valueOf(claims.get("userId")));
            AuthenticatedUser user = new AuthenticatedUser(userId, claims.get("email", String.class), role);
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(user, null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + role)));
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
            filterChain.doFilter(withIdentityHeaders(request, identityHeaders(claims)), response);
        } catch (JwtException | IllegalArgumentException | UnauthorizedException exception) {
            SecurityContextHolder.clearContext();
            apiErrorSecurityHandler.commence(request, response,
                    new BadCredentialsException("Invalid or expired JWT", exception));
        }
    }

    private Claims parseAccessToken(String token) {
        Claims claims = Jwts.parser().verifyWith(signingKey).build().parseSignedClaims(token).getPayload();
        if (!"ACCESS".equals(claims.get("token_type", String.class))
                || !issuer.equals(claims.getIssuer())
                || claims.getAudience() == null
                || !claims.getAudience().contains(audience)
                || claims.getExpiration() == null
                || claims.getId() == null
                || claims.getId().isBlank()
                || claims.get("userId") == null
                || claims.get("role") == null
                || !USER_ROLES.contains(claims.get("role", String.class))) {
            throw new UnauthorizedException("Invalid or expired JWT");
        }
        return claims;
    }

    private boolean matchesInternalToken(String candidate) {
        return candidate != null && MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8), candidate.getBytes(StandardCharsets.UTF_8));
    }

    private boolean isInternalRequest(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        return (HttpMethod.PUT.matches(method) && path.matches("/enrollments/\\d+/(confirm|fail|refund)"))
                || (HttpMethod.GET.matches(method) && path.equals("/enrollments/count"));
    }

    private Map<String, String> identityHeaders(Claims claims) {
        Map<String, String> headers = new HashMap<>();
        headers.put("x-user-id", String.valueOf(claims.get("userId")));
        headers.put("x-user-role", claims.get("role", String.class));
        addHeader(headers, "x-user-email", claims.get("email", String.class));
        addHeader(headers, "x-user-name", claims.get("name", String.class));
        addHeader(headers, "x-user-department", claims.get("department", String.class));
        return headers;
    }

    private void addHeader(Map<String, String> headers, String name, String value) {
        if (value != null) {
            headers.put(name, value);
        }
    }

    private HttpServletRequest withIdentityHeaders(HttpServletRequest request, Map<String, String> identity) {
        return new HttpServletRequestWrapper(request) {
            @Override
            public String getHeader(String name) {
                if (isUserHeader(name)) {
                    return identity.get(name.toLowerCase(Locale.ROOT));
                }
                return super.getHeader(name);
            }

            @Override
            public Enumeration<String> getHeaders(String name) {
                String value = getHeader(name);
                return Collections.enumeration(value == null ? List.of() : List.of(value));
            }

            @Override
            public Enumeration<String> getHeaderNames() {
                List<String> names = new ArrayList<>();
                Enumeration<String> original = super.getHeaderNames();
                while (original.hasMoreElements()) {
                    String name = original.nextElement();
                    if (!isUserHeader(name)) {
                        names.add(name);
                    }
                }
                identity.keySet().forEach(names::add);
                return Collections.enumeration(names);
            }
        };
    }

    private boolean isUserHeader(String name) {
        return name != null && name.toLowerCase(Locale.ROOT).startsWith("x-user-");
    }
}
