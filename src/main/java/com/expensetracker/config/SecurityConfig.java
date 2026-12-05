package com.expensetracker.config;

import com.expensetracker.security.CsrfHeaderFilter;
import com.expensetracker.security.IdempotencyFilter;
import com.expensetracker.security.RestAccessDeniedHandler;
import com.expensetracker.security.RestAuthenticationEntryPoint;
import com.expensetracker.security.SessionAuthenticationFilter;
import com.expensetracker.security.SessionCookieManager;
import com.expensetracker.service.SessionService;
import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * The security rulebook of the whole application: which URLs are public, which need a login,
 * how the login cookie is recognised, and which websites may call the API.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /** BCrypt: slow on purpose, salted automatically. The only way NEW passwords are hashed. */
    @Bean
    public PasswordEncoder passwordEncoder(AuthProperties props) {
        return new BCryptPasswordEncoder(props.getBcryptStrength());
    }

    /**
     * We do our own login (AuthService), so Spring's built-in "user" with a random password printed in the
     * log must not exist. Defining this bean switches that default off. It never finds anybody.
     */
    @Bean
    public UserDetailsService noUserDetailsService() {
        return username -> {
            throw new UsernameNotFoundException("Not used: logins are handled by AuthService");
        };
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   SessionService sessionService,
                                                   SessionCookieManager cookieManager,
                                                   RestAuthenticationEntryPoint entryPoint,
                                                   RestAccessDeniedHandler accessDeniedHandler,
                                                   @Qualifier("corsConfigurationSource") CorsConfigurationSource corsSource,
                                                   @Value("${app.diagnostics.enabled:false}") boolean diagnostics)
            throws Exception {

        http
                .cors(cors -> cors.configurationSource(corsSource))
                // Spring's token-based CSRF is replaced by CsrfHeaderFilter + SameSite cookie + CORS (see that class).
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                // No server-side HttpSession: our own user_sessions table is the only session store.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(rules -> {
                    rules.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll();          // browser CORS pre-checks
                    rules.requestMatchers(HttpMethod.GET, "/", "/index.html", "/favicon.ico", "/api-config.js",
                            "/assets/**").permitAll();                                // the website itself
                    rules.requestMatchers(HttpMethod.GET, "/api/health").permitAll();      // hosting platforms ping this
                    rules.requestMatchers(HttpMethod.POST,
                            "/api/auth/register", "/api/auth/login", "/api/auth/logout").permitAll();
                    rules.requestMatchers(HttpMethod.POST,
                            "/api/auth/password-reset/request", "/api/auth/password-reset/verify",
                            "/api/auth/password-reset/confirm").permitAll();
                    rules.requestMatchers("/error").permitAll();
                    if (diagnostics) {
                        rules.requestMatchers(HttpMethod.GET, "/api/health/db", "/api/diagnostics/**").permitAll();
                    } else {
                        rules.requestMatchers("/api/health/db", "/api/diagnostics/**").denyAll();
                    }
                    rules.anyRequest().authenticated();                                    // everything else: login needed
                })
                .addFilterBefore(new CsrfHeaderFilter(), UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new SessionAuthenticationFilter(sessionService, cookieManager),
                        UsernamePasswordAuthenticationFilter.class)
                // After login is known: a retried "create" (same Idempotency-Key) is answered, not saved twice.
                .addFilterAfter(new IdempotencyFilter(), SessionAuthenticationFilter.class);

        return http.build();
    }

    /** Which frontend addresses may call the API from a browser (and send the login cookie). */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins:}") List<String> allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins.stream().map(String::trim).filter(o -> !o.isEmpty()).toList());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Content-Type", "Accept", CsrfHeaderFilter.HEADER_NAME,
                IdempotencyFilter.HEADER_NAME));
        config.setAllowCredentials(true);          // lets the browser send the login cookie
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
