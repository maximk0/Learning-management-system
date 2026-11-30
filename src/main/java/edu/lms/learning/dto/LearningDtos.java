package edu.lms.learning.dto;

import edu.lms.learning.entity.EnrollmentStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class LearningDtos {
    private LearningDtos() {}

    public record EnrollmentView(long id, long studentId, String studentName, long courseId,
                                 String courseTitle, Instant enrollDate, EnrollmentStatus status) {}

    public record EnrollmentChange(EnrollmentView enrollment, boolean created) {}

    public record Completion(long id, long lessonId, Instant completedAt) {}

    public record Progress(long completedLessons, long totalLessons, boolean completed) {}

    public record ReviewInput(@NotNull @Min(1) @Max(5) Integer rating, @NotBlank @Size(max = 3000) String comment) {}

    public record ReviewView(long id, long courseId, long studentId, String studentName,
                             int rating, String comment, Instant createdAt) {}

    public record SessionInput(@NotBlank @Size(max = 160) String title,
                               @NotNull Instant startsAt, @NotNull Instant endsAt,
                               @Size(max = 300) String location, @Size(max = 500) String meetingUrl) {}

    public record SessionView(long id, long courseId, String title, Instant startsAt, Instant endsAt,
                              String location, String meetingUrl) {}
}
