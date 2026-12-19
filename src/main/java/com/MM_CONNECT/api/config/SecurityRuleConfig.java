//package com.MM_CONNECT.api.config;
//
//import com.MM_CONNECT.api.auth.JwtAuthFilter;
//import org.springframework.context.annotation.Bean;
//import org.springframework.context.annotation.Configuration;
//import org.springframework.security.config.annotation.web.builders.HttpSecurity;
//import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
//import org.springframework.security.config.http.SessionCreationPolicy;
//import org.springframework.security.web.SecurityFilterChain;
//import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
//
//import org.springframework.web.cors.CorsConfiguration;
//import org.springframework.web.cors.CorsConfigurationSource;
//import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
//
//import java.util.List;
//
//@Configuration
//public class SecurityRuleConfig {
//
//    private final JwtAuthFilter tokenFilter;
//
//    public SecurityRuleConfig(JwtAuthFilter tokenFilter) {
//        this.tokenFilter = tokenFilter;
//    }
//
//    @Bean
//    public SecurityFilterChain defineSecurityGrid(HttpSecurity http) throws Exception {
//        http
//                .csrf(AbstractHttpConfigurer::disable)
//                .cors(AbstractHttpConfigurer::disable)
//                // APIs are stateless, no backend session cookies used
//                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
//                .authorizeHttpRequests(rules -> rules
//                        // Allow these endpoints without authentication
//                        .requestMatchers("/v1/auth/**").permitAll()
//                        .requestMatchers("/v1/config").permitAll() // Mobile app needs this on launch
//                        .requestMatchers("/actuator/health").permitAll()
//                        .requestMatchers("/swagger-ui/**", "/v3/api-docs/**").permitAll()
//                        .requestMatchers("/").permitAll()
//                        .requestMatchers("/index.html").permitAll()
//                        .requestMatchers("/phone.html").permitAll()
//                        .requestMatchers(org.springframework.http.HttpMethod.OPTIONS, "/**").permitAll()
//
//                        // Block EVERYTHING else
//                        .anyRequest().authenticated()
//                )
//                // Inject our custom filter right before the default Spring password filter
//                .addFilterBefore(tokenFilter, UsernamePasswordAuthenticationFilter.class);
//
//        return http.build();
//    }
//    @Bean
//    public CorsConfigurationSource corsConfigurationSource() {
//        CorsConfiguration config = new CorsConfiguration();
//        config.setAllowedOriginPatterns(List.of("*")); // Allow any browser origin for dev
//        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
//        //need to remove later
//        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "ngrok-skip-browser-warning", "Accept", "Origin"));
//        config.setMaxAge(3600L);
//        ///
//        config.setAllowedHeaders(List.of("*"));
//
//        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
//        source.registerCorsConfiguration("/**", config);
//        return source;
//    }
//}


package com.MM_CONNECT.api.config;

import com.MM_CONNECT.api.auth.JwtAuthFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.net.URI;
import java.util.Arrays;
import java.util.List;

@Configuration
public class SecurityRuleConfig {

    private final JwtAuthFilter tokenFilter;

    public SecurityRuleConfig(JwtAuthFilter tokenFilter) {
        this.tokenFilter = tokenFilter;
    }

    @Bean
    public SecurityFilterChain defineSecurityGrid(HttpSecurity http, Environment environment) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                // Uses the CorsConfigurationSource bean defined below
                .cors(Customizer.withDefaults())
                // APIs are stateless, no backend session cookies used
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(rules -> {
                    if (environment.acceptsProfiles(Profiles.of("prod"))) {
                        rules.requestMatchers("/", "/index.html", "/phone.html",
                                "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**").denyAll();
                    }
                    rules
                        // CORS preflight requests must never require authentication
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                        .requestMatchers(HttpMethod.POST, "/v1/account/deletion", "/v1/account/deletion/otp/**").hasRole("USER")
                        .requestMatchers("/v1/push/devices", "/v1/push/devices/**").hasRole("USER")

                        // Allow these endpoints without authentication
                        .requestMatchers("/v1/auth/**").permitAll()
                        .requestMatchers("/v1/config").permitAll() // Mobile app needs this on launch
                        .requestMatchers(HttpMethod.GET, "/v1/app-version").permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers("/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/").permitAll()
                        .requestMatchers("/index.html").permitAll()
                        .requestMatchers("/phone.html").permitAll()

                        .requestMatchers("/v1/admin/**").hasAnyRole("ADMIN", "SUPERADMIN")

                        // Block EVERYTHING else
                        .anyRequest().authenticated();
                })
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, failure) -> {
                            response.setStatus(401);
                            response.setContentType("application/problem+json");
                            response.getWriter().write("{\"status\":401,\"title\":\"Unauthorized\",\"detail\":\"A valid access token is required.\"}");
                        })
                        .accessDeniedHandler((request, response, failure) -> {
                            response.setStatus(403);
                            response.setContentType("application/problem+json");
                            response.getWriter().write("{\"status\":403,\"title\":\"Forbidden\",\"detail\":\"Permission denied.\"}");
                        }))
                // Inject our custom filter right before the default Spring password filter
                .addFilterBefore(tokenFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${security.cors.allowed-origins:*}") String allowedOrigins,
            Environment environment) {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim).filter(origin -> !origin.isEmpty()).toList();
        if (environment.acceptsProfiles(Profiles.of("prod"))) {
            for (String origin : origins) {
                URI uri = URI.create(origin);
                if (origin.contains("*") || uri.getHost() == null || uri.getUserInfo() != null
                        || !("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()))
                        || !origin.equals(uri.getScheme() + "://" + uri.getRawAuthority())) {
                    throw new IllegalStateException("Production CORS requires exact http(s) origins without paths or wildcards");
                }
            }
            config.setAllowedOrigins(origins);
        } else {
            config.setAllowedOriginPatterns(origins); // Preserve the existing local wildcard default.
        }
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("Authorization"));
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
