package edu.lms.common.api;

import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.PathItem.HttpMethod;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfiguration {
    private static final Set<String> PUBLIC_READS = Set.of(
            "/api/csrf", "/api/courses", "/api/courses/{id}", "/api/categories", "/api/categories/{id}",
            "/api/tags", "/api/tags/{id}", "/api/courses/{id}/reviews",
            "/api/courses/{courseId}/sessions", "/api/courses/{courseId}/sessions/{id}");
    private static final Map<String, String> ERRORS = Map.of(
            "400", "Malformed request or validation failure",
            "401", "Sign in to continue",
            "403", "Operation forbidden or CSRF token missing",
            "404", "Resource not found or not visible",
            "409", "State, integrity or concurrency conflict");

    @Bean
    OpenApiCustomizer documentApiContract() {
        return api -> {
            ModelConverters.getInstance().read(ErrorDto.class).forEach(api.getComponents()::addSchemas);
            api.getPaths().forEach((path, item) -> item.readOperationsMap().forEach((method, operation) -> {
                boolean read = method == HttpMethod.GET;
                boolean publicOperation = read ? PUBLIC_READS.contains(path) : path.equals("/api/users/register");
                SecurityRequirement requirement = new SecurityRequirement();
                if (!publicOperation) {
                    requirement.addList("session");
                }
                if (!read) {
                    requirement.addList("csrf");
                }
                operation.setSecurity(requirement.isEmpty() ? List.of() : List.of(requirement));
                ApiResponse created = operation.getResponses().get("201");
                if (created != null) {
                    created.addHeaderObject("Location", new Header().description("Path to the created resource")
                            .schema(new StringSchema()));
                }
                ERRORS.forEach((status, message) -> operation.getResponses().putIfAbsent(status,
                        new ApiResponse().description(message).content(new Content().addMediaType(
                                "application/json", new MediaType().schema(new Schema<ErrorDto>()
                                        .$ref("#/components/schemas/ErrorDto"))))));
            }));
        };
    }
}
