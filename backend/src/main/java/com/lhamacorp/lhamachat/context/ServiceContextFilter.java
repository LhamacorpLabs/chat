package com.lhamacorp.lhamachat.context;

import com.lhamacorp.lhamachat.client.AuthClient;
import com.lhamacorp.lhamachat.exception.UnauthorizedException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class ServiceContextFilter extends OncePerRequestFilter {

    private final AuthClient authClient;

    public ServiceContextFilter(AuthClient authClient) {
        this.authClient = authClient;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        if (isOptionsRequest(request)) {
            handleOptionsRequest(response);
            return;
        }

        if (shouldSkipAuthentication(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            UserContext user = extractCurrentUser(request);
            if (user == null) {
                response.sendError(HttpStatus.UNAUTHORIZED.value(), "Unauthorized: User not found");
                return;
            }

            UserContextHolder.set(user);
            try {
                filterChain.doFilter(request, response);
            } finally {
                UserContextHolder.clear();
            }
        } catch (UnauthorizedException e) {
            response.sendError(HttpStatus.UNAUTHORIZED.value(), "Unauthorized: Invalid token");
        }
    }

    private boolean isOptionsRequest(HttpServletRequest request) {
        return "OPTIONS".equalsIgnoreCase(request.getMethod());
    }

    private void handleOptionsRequest(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setHeader("Access-Control-Allow-Origin", "*");
        response.setHeader("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        response.setHeader("Access-Control-Allow-Headers", "Authorization, Content-Type");
        response.setHeader("Access-Control-Max-Age", "3600");
    }

    private boolean shouldSkipAuthentication(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.equals("/actuator") || path.startsWith("/actuator/") || path.startsWith("/api/mqtt/");
    }

    private UserContext extractCurrentUser(HttpServletRequest request) {
        String token = request.getHeader("Authorization");
        return token != null ? authClient.current(token) : null;
    }
}