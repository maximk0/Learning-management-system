package edu.lms.assignments.dto;

import edu.lms.assignments.entity.SubmissionStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class AssignmentDtos {
    private AssignmentDtos() {}

    public record AssignmentInput(@NotBlank @Size(max = 160) String title,
                                  @NotBlank @Size(max = 5000) String description,
                                  @NotNull Instant dueDate, @NotNull @Positive Integer maxScore) {}

    public record AssignmentView(long id, long lessonId, String title, String description, Instant dueDate,
                                  int maxScore) {}

    public record SubmissionInput(@NotBlank @Size(max = 10000) String content) {}

    public record GradeInput(@NotNull @PositiveOrZero Integer score, @Size(max = 3000) String feedback) {}

    public record SubmissionView(long id, long assignmentId, long studentId, String studentName, Instant submittedAt,
                                 String content, Integer score, int maxScore, String feedback, SubmissionStatus status) {}
}
