package edu.lms.catalog.mapper;

import edu.lms.catalog.dto.CatalogDtos.*;
import edu.lms.catalog.entity.*;
import java.util.Comparator;

public final class CatalogMapper {
    private CatalogMapper() {}

    public static CourseView course(Course course) {
        return new CourseView(course.getId(), course.getTitle(), course.getDescription(),
                new Named(course.getCategory().getId(), course.getCategory().getName()),
                new Named(course.getTeacher().getId(), course.getTeacher().getName()),
                course.getDuration(), course.getStartDate(), course.getStatus(),
                course.getTags().stream().map(tag -> new Named(tag.getId(), tag.getName()))
                        .sorted(Comparator.comparing(Named::name).thenComparingLong(Named::id)).toList());
    }

    public static ModuleView module(CourseModule module) {
        return new ModuleView(module.getId(), module.getCourse().getId(), module.getTitle(),
                module.getDescription(), module.getOrderIndex(),
                module.getLessons().stream().map(CatalogMapper::lesson).toList());
    }

    public static LessonView lesson(Lesson lesson) {
        return new LessonView(lesson.getId(), lesson.getModule().getId(), lesson.getTitle(),
                lesson.getContent(), lesson.getVideoUrl(), lesson.getOrderIndex());
    }
}
