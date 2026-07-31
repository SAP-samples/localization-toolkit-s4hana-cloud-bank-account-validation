package com.sap.poland.whitelist.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Finding #4 (CWE-306): require an authenticated caller for every endpoint.
 *
 * <p>The application is a stateless XSUAA-protected resource server: callers must present
 * a valid OAuth2 bearer token issued by the bound xsuaa service instance. The JWT decoder
 * is auto-configured by {@code resourceserver-security-spring-boot-starter} from the
 * service binding (VCAP_SERVICES), so an xsuaa instance built from {@code xs-security.json}
 * must be bound to the application for this configuration to start.
 *
 * <p><b>Draft for review, not for merge/deploy as-is:</b> enabling this changes the calling
 * contract - the SAP S/4HANA Online Validation Framework must be configured to send a token,
 * and an xsuaa instance must be created and bound. Without a binding the context fails to
 * start on purpose (fail closed).
 *
 * <p>To additionally enforce a scope instead of only authentication, replace
 * {@code anyRequest().authenticated()} with, e.g.,
 * {@code anyRequest().hasAuthority("SCOPE_" + "$XSAPPNAME.Validate")}.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfiguration {

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth.jwt(Customizer.withDefaults()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable());
        return http.build();
    }
}
