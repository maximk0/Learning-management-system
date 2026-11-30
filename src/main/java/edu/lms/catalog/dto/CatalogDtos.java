package edu.lms.catalog.dto;

import edu.lms.catalog.entity.CourseStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

public final class CatalogDtos {
    private CatalogDtos() {}

    public record NameInput(@NotBlank @Size(max = 100) String name) {}

    public record Named(long id, String name) {}

    public record CourseInput(@NotBlank @Size(max = 160) String title,
                              @NotBlank @Size(max = 5000) String description,
                              @NotNull @Positive Long categoryId, @NotNull @Positive Long teacherId,
                              @NotNull @Positive @Max(3650) Integer duration, @NotNull LocalDate startDate) {}

    public record CourseView(long id, String title, String description, Named category, Named teacher,
                             int duration, LocalDate startDate, CourseStatus status, List<Named> tags) {}

    public record CoursePage(List<CourseView> content, int page, int size, long totalElements, int totalPages) {}

    public record TagsInput(@NotNull @Size(max = 50) Set<@NotNull @Positive Long> tagIds) {}

    public record ModuleInput(@NotBlank @Size(max = 160) String title,
                              @NotBlank @Size(max = 5000) String description,
                              @NotNull @PositiveOrZero Integer orderIndex) {}

    public record LessonInput(@NotBlank @Size(max = 160) String title,
                              @NotBlank @Size(max = 10000) String content,
                              @Size(max = 500) String videoUrl, @NotNull @PositiveOrZero Integer orderIndex) {}

    public record ModuleView(long id, long courseId, String title, String description, int orderIndex,
                             List<LessonView> lessons) {}

    public record LessonView(long id, long moduleId, String title, String content, String videoUrl, int orderIndex) {}

    public record Structure(CourseView course, List<ModuleView> modules) {}
}
