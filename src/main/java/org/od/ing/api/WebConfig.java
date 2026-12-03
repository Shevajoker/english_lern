package org.od.ing.api;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AuthPlayerResolver authPlayerResolver;

    public WebConfig(AuthPlayerResolver authPlayerResolver) {
        this.authPlayerResolver = authPlayerResolver;
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(authPlayerResolver);
    }
}