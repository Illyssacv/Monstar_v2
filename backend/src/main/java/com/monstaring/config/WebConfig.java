package com.monstaring.config;

import com.monstaring.http.RateLimits;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final RateLimits limits;

    public WebConfig(RateLimits limits) { this.limits = limits; }

    /** Giới hạn chung cho mọi endpoint công khai của web khách. */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                limits.shopRequest(request);
                return true;
            }
        }).addPathPatterns("/api/shop/**").excludePathPatterns("/api/shop/images/**");
        // Một trang có thể có vài chục ảnh, nên đếm riêng để không ăn hết lượt của khách
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                limits.shopImage(request);
                return true;
            }
        }).addPathPatterns("/api/shop/images/**");
    }

    /** Swagger UI viết tay nằm ở resources/static/swagger. */
    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addRedirectViewController("/swagger", "/swagger/");   // cần dấu "/" cuối để tải openapi.yaml tương đối
        registry.addViewController("/swagger/").setViewName("forward:/swagger/index.html");
    }
}
