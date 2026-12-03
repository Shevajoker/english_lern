package org.od.ing.api;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class SpaFallbackFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String method = request.getMethod();
        if (("GET".equals(method) || "HEAD".equals(method)) && shouldFallback(request)) {
            request.getRequestDispatcher("/index.html").forward(request, response);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean shouldFallback(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path.startsWith("/api/") || path.equals("/api") || path.startsWith("/ws")) {
            return false;
        }
        if (path.startsWith("/assets/") || path.equals("/index.html")) {
            return false;
        }
        try {
            String resource = "/static" + ("/".equals(path) ? "/index.html" : path);
            return request.getServletContext().getResource(resource) == null;
        } catch (Exception e) {
            return true;
        }
    }
}