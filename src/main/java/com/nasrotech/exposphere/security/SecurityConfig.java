package com.nasrotech.exposphere.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.enums.ErrorCode;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Admin security (4.1, Q-4.1-1): server-side session cookie and a CSRF token, only for {@code /api/v1/auth/**} and
 * {@code /api/v1/admin/**}. The public website API (health, enquiries) stays open and without CSRF (R-10), and keeps
 * working without cookies. The backend is the gate (X4-1): every admin endpoint needs a signed-in ADMIN or STAFF.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    public static final String CSRF_HEADER = "X-CSRF-TOKEN";
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "TRACE", "OPTIONS");

    @Bean
    public PasswordEncoder passwordEncoder(AppProperties props) {
        return new BCryptPasswordEncoder(props.getSecurity().getBcryptStrength());
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public CsrfTokenRepository csrfTokenRepository() {
        HttpSessionCsrfTokenRepository repository = new HttpSessionCsrfTokenRepository();
        repository.setHeaderName(CSRF_HEADER);
        return repository;
    }

    @Bean
    public SignInRateLimiter signInRateLimiter(Clock clock, AppProperties props) {
        return new SignInRateLimiter(clock, props);
    }

    /** Web only: commands such as create-admin start without a web server and have no HttpSecurity. */
    @Bean
    @ConditionalOnWebApplication
    public SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper json, AppProperties props,
            AdminUserRepository users, SecurityContextRepository contextRepository,
            CsrfTokenRepository csrfRepository, Clock clock) throws Exception {
        SecurityErrorWriter errors = new SecurityErrorWriter(json);
        PathPatternRequestMatcher.Builder path = PathPatternRequestMatcher.withDefaults();
        RequestMatcher protectedApi = new OrRequestMatcher(path.matcher("/api/v1/auth/**"),
                path.matcher("/api/v1/admin/**"));
        RequestMatcher needsCsrf = request -> !SAFE_METHODS.contains(request.getMethod())
                && protectedApi.matches(request);

        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfRepository)
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                        .requireCsrfProtectionMatcher(needsCsrf))
                .securityContext(context -> context.securityContextRepository(contextRepository))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .requestCache(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(path.matcher(HttpMethod.GET, "/api/v1/auth/csrf")).permitAll()
                        .requestMatchers(path.matcher(HttpMethod.POST, "/api/v1/auth/login")).permitAll()
                        .requestMatchers(path.matcher("/api/v1/auth/**")).authenticated()
                        .requestMatchers(path.matcher("/api/v1/admin/**")).hasAnyRole("ADMIN", "STAFF")
                        .anyRequest().permitAll())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(entryPoint(errors))
                        .accessDeniedHandler(accessDenied(errors)))
                .addFilterAfter(new AdminSessionFilter(users, contextRepository, errors, props, clock),
                        SecurityContextHolderFilter.class);
        return http.build();
    }

    private static AuthenticationEntryPoint entryPoint(SecurityErrorWriter errors) {
        return (request, response, ex) -> errors.write(request, response, HttpStatus.UNAUTHORIZED,
                ErrorCode.AUTH_FAILED, "Please sign in.");
    }

    private static AccessDeniedHandler accessDenied(SecurityErrorWriter errors) {
        return (request, response, ex) -> {
            if (ex instanceof CsrfException) {
                errors.write(request, response, HttpStatus.FORBIDDEN, ErrorCode.CSRF_INVALID,
                        "Your security token is missing or out of date. Reload the page and try again.");
            } else if (mustChangePassword(request)) {
                errors.write(request, response, HttpStatus.FORBIDDEN, ErrorCode.PASSWORD_CHANGE_REQUIRED,
                        "Change your temporary password before continuing.");
            } else {
                errors.write(request, response, HttpStatus.FORBIDDEN, ErrorCode.ACCESS_DENIED,
                        "You do not have permission to do this.");
            }
        };
    }

    private static boolean mustChangePassword(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof AdminPrincipal principal
                && principal.mustChangePassword();
    }
}
