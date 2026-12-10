package top.egon.cola.platform.tianxuan.starter.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import top.egon.cola.platform.tianxuan.adapter.filter.OrganizationAuthContextFilter;

import java.io.IOException;

/**
 * Fallback stateless security chain used only when Tianquan-Shoubing OAuth2 is explicitly disabled
 * for internal cluster-network operations.
 */
@Configuration(value = "internalOpsSecurityConfiguration", proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "egon.cola.platform.tianquan.shoubing", name = "enabled", havingValue = "false")
public class InternalOpsSecurityConfiguration {

    @Bean("internalOpsSecurityFilterChain")
    @Order(Ordered.LOWEST_PRECEDENCE)
    SecurityFilterChain internalOpsSecurityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .requestCache(cache -> cache.disable())
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/actuator/health/**", "/actuator/info", "/actuator/prometheus").permitAll()
                        .requestMatchers("/api/v1/tianxuan/**").permitAll()
                        .anyRequest().denyAll());
        return http.build();
    }

    @Bean("internalOpsDisableAuthContextFilterRegistration")
    FilterRegistrationBean<OrganizationAuthContextFilter> disableAuthContextFilterRegistration(
            @Qualifier("organizationAuthContextFilter") OrganizationAuthContextFilter filter) {
        FilterRegistrationBean<OrganizationAuthContextFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean("internalOpsTenantMdcFilterRegistration")
    FilterRegistrationBean<OncePerRequestFilter> internalOpsTenantMdcFilterRegistration() {
        FilterRegistrationBean<OncePerRequestFilter> registration = new FilterRegistrationBean<>(new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request,
                                            HttpServletResponse response,
                                            FilterChain filterChain) throws ServletException, IOException {
                boolean added = false;
                if (!StringUtils.hasText(MDC.get("tenantId"))) {
                    String header = request.getHeader("X-Tenant-Id");
                    MDC.put("tenantId", StringUtils.hasText(header) ? header.trim() : "1");
                    added = true;
                }
                try {
                    filterChain.doFilter(request, response);
                } finally {
                    if (added) {
                        MDC.remove("tenantId");
                    }
                }
            }
        });
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 20);
        return registration;
    }
}
