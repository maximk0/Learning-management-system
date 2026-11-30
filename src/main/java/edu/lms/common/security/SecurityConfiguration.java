package edu.lms.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.lms.common.api.ApiErrors;
import edu.lms.common.api.ApiProblem;
import edu.lms.users.repository.UserRepository;
import edu.lms.users.service.UserService;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

@Configuration
@OpenAPIDefinition(info = @Info(title = "Learning Management System", version = "1.0",
        description = "Sign in at /login and obtain a token from /api/csrf before sending a mutation."))
@SecurityScheme(name = "session", type = SecuritySchemeType.APIKEY, in = SecuritySchemeIn.COOKIE, paramName = "JSESSIONID")
@SecurityScheme(name = "csrf", type = SecuritySchemeType.APIKEY, in = SecuritySchemeIn.HEADER, paramName = "X-CSRF-TOKEN")
public class SecurityConfiguration {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService userDetails(UserRepository users) {
        return email -> users.findByEmail(UserService.normalizeEmail(email))
                .map(LmsPrincipal::new)
                .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, ApiErrors errors, ObjectMapper json) throws Exception {
        RequestMatcher api = PathPatternRequestMatcher.withDefaults().matcher("/api/**");
        var login = new LoginUrlAuthenticationEntryPoint("/login");
        AuthenticationEntryPoint unauthenticated = (request, response, exception) -> {
            if (api.matches(request)) {
                write(request, response, ApiProblem.unauthenticated(), errors, json);
            } else {
                login.commence(request, response, exception);
            }
        };
        AccessDeniedHandler denied = (request, response, exception) -> {
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            boolean authenticated = authentication != null && !(authentication instanceof AnonymousAuthenticationToken);
            if (!authenticated) {
                unauthenticated.commence(request, response, null);
            } else if (api.matches(request)) {
                write(request, response, ApiProblem.forbidden(), errors, json);
            } else {
                response.sendError(403);
            }
        };

        return http.authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/login", "/register", "/error", "/courses/*", "/styles.css",
                                "/actuator/health", "/actuator/health/readiness", "/api/csrf", "/v3/api-docs/**", "/swagger-ui/**",
                                "/swagger-ui.html").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/courses", "/api/courses/*",
                                "/api/categories", "/api/categories/*", "/api/tags", "/api/tags/*",
                                "/api/courses/*/reviews", "/api/courses/*/sessions",
                                "/api/courses/*/sessions/*").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/users/register").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex.accessDeniedHandler(denied).authenticationEntryPoint(unauthenticated))
                .formLogin(form -> form.loginPage("/login").defaultSuccessUrl("/", true).permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/"))
                .build();
    }

    private static void write(HttpServletRequest request, HttpServletResponse response, ApiProblem problem,
                              ApiErrors errors, ObjectMapper json) throws IOException {
        response.setStatus(problem.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(), errors.body(problem, request, Map.of()));
    }
}
