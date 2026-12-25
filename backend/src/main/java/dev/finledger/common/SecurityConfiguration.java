package dev.finledger.common;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfiguration {
    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/", "/index.html", "/assets/**", "/api/v1/readiness",
                        "/actuator/health/liveness", "/actuator/health/readiness", "/api/v1/session").permitAll()
                .requestMatchers("/api/v1/accounts", "/api/v1/accounts/**", "/api/v1/transfer-requests/**").hasRole("CUSTOMER")
                .requestMatchers("/api/v1/operations/**").hasRole("ANALYST")
                .requestMatchers("/api/v1/transfers/*/decisions", "/api/v1/transfers/*/reversals").hasRole("ANALYST")
                .requestMatchers("/api/v1/transfers", "/api/v1/transfers/*").authenticated()
                .anyRequest().denyAll())
            .formLogin(form -> form.loginProcessingUrl("/api/v1/session")
                .successHandler((req,res,auth) -> res.setStatus(204))
                .failureHandler((req,res,ex) -> res.setStatus(401)))
            .logout(logout -> logout.logoutRequestMatcher(req -> "DELETE".equals(req.getMethod()) && "/api/v1/session".equals(req.getServletPath()))
                .logoutSuccessHandler((req,res,auth) -> res.setStatus(204)).deleteCookies("JSESSIONID"))
            .exceptionHandling(errors -> errors.authenticationEntryPoint((req, res, ex) -> res.setStatus(401))
                .accessDeniedHandler((req,res,ex) -> res.setStatus(403)))
            .headers(headers -> headers.contentSecurityPolicy(csp -> csp.policyDirectives(
                "default-src 'self'; style-src 'self'; script-src 'self'; img-src 'self' data:; frame-ancestors 'none'; base-uri 'self'; form-action 'self'")))
            .build();
    }
}
