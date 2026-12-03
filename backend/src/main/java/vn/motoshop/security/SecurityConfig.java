package vn.motoshop.security;

import jakarta.servlet.DispatcherType;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.*;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.*;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.*;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.DefaultCorsProcessor;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

@Configuration
@org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }


    // xác thực đăng nhập
    @Bean
    AuthenticationManager authenticationManager(
            CustomUserDetailsService users, PasswordEncoder encoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }

    // kiểm soát quyen truy cap cheo cho ten mien
    @Bean
    CorsFilter corsFilter(
            @Value("${app.security.cors-origins}") List<String> origins, SecurityErrorHandler errors) {
        CorsConfiguration config = new CorsConfiguration();
        // lấy ds các domain đc phep gọi từ application.yml
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(
                List.of("Authorization", "Content-Type", "X-Requested-With", "X-CSRF-TOKEN"));

        // cho phep gui kem cookie
        config.setAllowCredentials(true);

        // cho phep luu cache trong 600s
        config.setMaxAge(600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();

        // ap dung toan bo quy tac tren cho api bat dau bang api
        source.registerCorsConfiguration("/api/**", config);
        CorsFilter filter = new CorsFilter(source);
        DefaultCorsProcessor delegate = new DefaultCorsProcessor();
        filter.setCorsProcessor(
                (configuration, request, response) -> {
                    if (CorsUtils.isCorsRequest(request) && configuration != null) {
                        HttpMethod method =
                                CorsUtils.isPreFlightRequest(request)
                                        ? HttpMethod.valueOf(request.getHeader("Access-Control-Request-Method"))
                                        : HttpMethod.valueOf(request.getMethod());
                        List<String> headers = new ArrayList<>();
                        for (String requestedHeaders :
                                Collections.list(request.getHeaders("Access-Control-Request-Headers"))) {
                            for (String requestedHeader : requestedHeaders.split(","))
                                headers.add(requestedHeader.trim());
                        }
                        if (configuration.checkOrigin(request.getHeader("Origin")) == null
                                || configuration.checkHttpMethod(method) == null
                                || (CorsUtils.isPreFlightRequest(request)
                                && configuration.checkHeaders(headers) == null)) {
                            errors.write(request, response, 403, "Nguồn hoặc yêu cầu CORS không được phép");
                            return false;
                        }
                    }
                    return delegate.processRequest(configuration, request, response);
                });
        return filter;
    }

    // khai báo một @Bean thuộc kiểu Filter Spring Boot sẽ tự động nhét nó vào chuỗi Filter toàn cục của Tomcat.
    // Nếu cũng dd corsFilter này vào trong SecurityFilterChain của Spring Security, thì một request gửi lên sẽ bị đi qua CorsFilter 2 lần
    @Bean
    org.springframework.boot.web.servlet.FilterRegistrationBean<CorsFilter> corsRegistration(
            CorsFilter corsFilter) {
        FilterRegistrationBean<CorsFilter> registration =
                new org.springframework.boot.web.servlet.FilterRegistrationBean<>(corsFilter);
        registration.setEnabled(false);
        return registration;
    }

    //  cau hinh cho chuỗi bảo mật HttpSecurity
    private HttpSecurity base(HttpSecurity http, SecurityErrorHandler errors) throws Exception {
        return http.csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(c -> c.disable())
                .formLogin(c -> c.disable())
                .httpBasic(c -> c.disable())
                .logout(c -> c.disable())
                .anonymous(a -> a.authorities("ROLE_GUEST"))
                .exceptionHandling(e -> e.authenticationEntryPoint(errors).accessDeniedHandler(errors));
    }

    @Bean
    @Order(1)
    SecurityFilterChain api(
            HttpSecurity http,
            ApiAccessPolicy policy,
            JwtService jwt,
            CustomUserDetailsService users,
            SecurityErrorHandler errors,
            AuthRateLimiter limiter,
            TrackingRateLimiter trackingLimiter,
            vn.motoshop.repository.UserRepository sessionUsers)
            throws Exception {
        base(http, errors)
                .securityMatcher("/api/**")
                .cors(c -> {})
                .securityContext(
                        c ->
                                c.securityContextRepository(
                                        new org.springframework.security.web.context
                                                .HttpSessionSecurityContextRepository()))
                // kiem tra token neu thoa man dong thoi 4 dk
                .csrf(
                        c ->
                                c.requireCsrfProtectionMatcher(
                                        request ->
                                                !Set.of("GET", "HEAD", "OPTIONS", "TRACE").contains(request.getMethod())
                                                        && request.getHeader("Authorization") == null
                                                        && request.getSession(false) != null
                                                        && request.getSession(false).getAttribute("SPRING_SECURITY_CONTEXT")
                                                        != null))
                .authorizeHttpRequests(
                        auth -> {
                            for (ApiAccessPolicy.Rule rule : policy.rules())
                                auth.requestMatchers(rule.matcher()).access(rule.manager());
                            auth.anyRequest().denyAll();
                        })
                .addFilterBefore(
                        new JwtAuthenticationFilter(jwt, users, errors),
                        UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new AuthRequestFilter(limiter, errors), JwtAuthenticationFilter.class)
                .addFilterBefore(
                        new TrackingRequestFilter(trackingLimiter, errors),
                        JwtAuthenticationFilter.class)
                .addFilterAfter(new SessionAccountFilter(sessionUsers), JwtAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain actuator(
            HttpSecurity http,
            JwtService jwt,
            CustomUserDetailsService users,
            SecurityErrorHandler errors)
            throws Exception {
        base(http, errors)
                .securityMatcher("/actuator/**")
                .authorizeHttpRequests(
                        a ->
                                a.requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**")
                                        .permitAll()
                                        .anyRequest()
                                        .hasRole("ADMIN"))
                .addFilterBefore(
                        new JwtAuthenticationFilter(jwt, users, errors),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    // Web MVC: form login và CSRF cho tất cả form Thymeleaf, giống bài Spring Security.
    @Bean
    @Order(3)
    SecurityFilterChain web(
            HttpSecurity http,
            AuthenticationManager manager,
            AuthRateLimiter limiter,
            vn.motoshop.repository.UserRepository sessionUsers,
            @Value("${app.security.docs-public:false}") boolean docsPublic)
            throws Exception {
        http.addFilterBefore(
                        new SessionAccountFilter(sessionUsers), UsernamePasswordAuthenticationFilter.class)
                .authenticationManager(manager)
                .anonymous(a -> a.authorities("ROLE_GUEST"))
                .authorizeHttpRequests(
                        a -> {
                            a.dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.FORWARD)
                                    .permitAll()
                                    .requestMatchers(
                                            "/css/**",
                                            "/fonts/**",
                                            "/js/**",
                                            "/images/**",
                                            "/art/**",
                                            "/favicon.ico",
                                            "/",
                                            "/products",
                                            "/products/**",
                                            "/motorcycles",
                                            "/accessories",
                                            "/search",
                                            "/about",
                                            "/contact",
                                            "/news",
                                            "/policies",
                                            "/articles/**",
                                            "/login",
                                            "/password/**",
                                            "/register",
                                            "/cart",
                                            "/cart/**",
                                            "/consultations",
                                            "/403",
                                            "/401",
                                            "/error")
                                    .permitAll()
                                    .requestMatchers(
                                            "/admin/users/**",
                                            "/admin/business/media/**",
                                            "/admin/business/ai-audit/**",
                                            "/admin/references/**",
                                            "/admin/analytics/**",
                                            "/admin/reindex",
                                            "/admin/import/**")
                                    .hasRole("ADMIN")
                                    .requestMatchers("/admin/products").hasAnyRole("ADMIN", "CUSTOMER")
//                      .requestMatchers("/admin/products/**").hasRole("ADMIN")
                                    .requestMatchers("/admin/**")
                                    .hasRole("ADMIN")
                                    .requestMatchers("/checkout", "/orders/**")
                                    .hasRole("CUSTOMER")
                                    .requestMatchers("/profile", "/account/password")
                                    .authenticated()
                                    .requestMatchers("/account/**")
                                    .hasRole("CUSTOMER");
                            if (docsPublic)
                                a.requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**")
                                        .permitAll();
                            else
                                a.requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**")
                                        .hasRole("ADMIN");
                            a.anyRequest().denyAll();
                        })
                .addFilterBefore(
                        new WebLoginRateFilter(limiter), UsernamePasswordAuthenticationFilter.class)
                .formLogin(
                        f ->
                                f.loginPage("/login")
                                        .successHandler(
                                                (request, response, authentication) -> {
                                                    limiter.succeeded(
                                                            authentication.getName().toLowerCase(java.util.Locale.ROOT));
                                                    boolean customer = false;
                                                    for (org.springframework.security.core.GrantedAuthority authority :
                                                            authentication.getAuthorities()) {
                                                        if (authority.getAuthority().equals("ROLE_CUSTOMER")) {
                                                            customer = true;
                                                            break;
                                                        }
                                                    }
                                                    response.sendRedirect(
                                                            request.getContextPath() + (customer ? "/cart" : "/admin"));
                                                })
                                        .failureHandler(
                                                (request, response, exception) -> {
                                                    limiter.failed(
                                                            java.util.Objects.toString(request.getParameter("username"), "")
                                                                    .toLowerCase(java.util.Locale.ROOT),
                                                            request.getRemoteAddr());
                                                    response.sendRedirect(request.getContextPath() + "/login?error");
                                                })
                                        .permitAll())
                .logout(
                        l ->
                                l.logoutSuccessUrl("/login?logout")
                                        .invalidateHttpSession(true)
                                        .deleteCookies("JSESSIONID"))
                .exceptionHandling(e -> e.accessDeniedPage("/403"));
        return http.build();
    }
}
