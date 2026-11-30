package edu.lms.catalog.service;

import edu.lms.catalog.dto.CatalogDtos.*;
import edu.lms.catalog.entity.*;
import edu.lms.catalog.mapper.CatalogMapper;
import edu.lms.catalog.repository.*;
import edu.lms.common.api.ApiProblem;
import edu.lms.common.security.Actor;
import edu.lms.learning.repository.EnrollmentRepository;
import edu.lms.users.entity.Role;
import edu.lms.users.entity.User;
import edu.lms.users.repository.UserRepository;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CatalogService {
    private static final Set<String> SORT_FIELDS = Set.of("title", "startDate", "duration", "id");
    private final CourseRepository courses;
    private final CategoryRepository categories;
    private final TagRepository tags;
    private final CourseModuleRepository modules;
    private final LessonRepository lessons;
    private final UserRepository users;
    private final EnrollmentRepository enrollments;
    private final CourseAccess access;

    public CatalogService(CourseRepository courses, CategoryRepository categories, TagRepository tags,
                          CourseModuleRepository modules, LessonRepository lessons, UserRepository users,
                          EnrollmentRepository enrollments, CourseAccess access) {
        this.courses = courses;
        this.categories = categories;
        this.tags = tags;
        this.modules = modules;
        this.lessons = lessons;
        this.users = users;
        this.enrollments = enrollments;
        this.access = access;
    }

    public CoursePage page(Actor actor, String search, Long categoryId, Long teacherId, Long tagId,
                           int page, int size, String sort, boolean descending) {
        if (!SORT_FIELDS.contains(sort) || page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw ApiProblem.invalid("Invalid sort or page; size must be between 1 and 100");
        }
        Sort ordering = Sort.by(descending ? Sort.Direction.DESC : Sort.Direction.ASC, sort);
        if (!sort.equals("id")) {
            ordering = ordering.and(Sort.by("id"));
        }
        long owner = actor != null && actor.role() == Role.TEACHER ? actor.id() : -1;
        Page<Long> ids = courses.findPage(search.strip().toLowerCase(Locale.ROOT), categoryId, teacherId,
                tagId, actor != null && actor.administrator(), owner, PageRequest.of(page, size, ordering));
        if (ids.isEmpty()) {
            return new CoursePage(List.of(), page, size, ids.getTotalElements(), ids.getTotalPages());
        }
        Map<Long, Course> byId = courses.fetchSummaries(ids.getContent()).stream()
                .collect(Collectors.toMap(Course::getId, Function.identity()));
        return new CoursePage(ids.getContent().stream().map(byId::get).map(CatalogMapper::course).toList(),
                page, size, ids.getTotalElements(), ids.getTotalPages());
    }

    public CourseView course(Actor actor, long id) {
        Course course = summary(id);
        access.requireVisible(course, actor);
        return CatalogMapper.course(course);
    }

    public Structure structure(Actor actor, long id) {
        Course course = summary(id);
        access.requireVisible(course, actor);
        access.requireContent(course, actor);
        courses.fetchModules(id);
        modules.fetchLessons(id);
        return new Structure(CatalogMapper.course(course), course.getModules().stream().map(CatalogMapper::module).toList());
    }

    @Transactional
    public CourseView create(Actor actor, CourseInput input) {
        requireTeacherSelection(actor, input.teacherId());
        Course course = new Course(category(input.categoryId()), teacher(input.teacherId()));
        course.setStatus(CourseStatus.DRAFT);
        apply(course, input);
        return CatalogMapper.course(courses.save(course));
    }

    @Transactional
    public CourseView update(Actor actor, long id, CourseInput input) {
        Course course = access.lock(id);
        access.requireManager(course, actor);
        access.requireEditable(course);
        requireTeacherSelection(actor, input.teacherId());
        course.assignTeacher(teacher(input.teacherId()));
        course.changeCategory(category(input.categoryId()));
        apply(course, input);
        return CatalogMapper.course(course);
    }

    @Transactional
    public CourseView setTags(Actor actor, long id, TagsInput input) {
        Course course = access.lock(id);
        access.requireManager(course, actor);
        access.requireEditable(course);
        List<Tag> selected = tags.findAllById(input.tagIds());
        if (selected.size() != input.tagIds().size()) {
            throw ApiProblem.missing("Tag");
        }
        course.replaceTags(selected);
        return CatalogMapper.course(course);
    }

    @Transactional
    public CourseView publish(Actor actor, long id) {
        Course course = access.lock(id);
        access.requireManager(course, actor);
        access.requireEditable(course);
        modules.fetchLessons(id);
        if (course.getModules().isEmpty() || course.getModules().stream().anyMatch(module -> module.getLessons().isEmpty())) {
            throw ApiProblem.conflict("A published course needs at least one lesson in each module");
        }
        course.setStatus(CourseStatus.PUBLISHED);
        return CatalogMapper.course(course);
    }

    @Transactional
    public CourseView archive(Actor actor, long id) {
        Course course = access.lock(id);
        access.requireManager(course, actor);
        if (course.getStatus() == CourseStatus.DRAFT) {
            throw ApiProblem.conflict("Publish the course before archiving it");
        }
        course.setStatus(CourseStatus.ARCHIVED);
        return CatalogMapper.course(course);
    }

    @Transactional
    public void delete(Actor actor, long id) {
        Course course = access.lock(id);
        access.requireManager(course, actor);
        requireDraft(course);
        if (enrollments.existsByCourseId(id)) {
            throw ApiProblem.conflict("A course with student records cannot be deleted");
        }
        courses.delete(course);
    }

    public ModuleView module(Actor actor, long id) {
        CourseModule module = requireModule(id);
        access.requireContent(module.getCourse(), actor);
        return CatalogMapper.module(module);
    }

    public List<ModuleView> modules(Actor actor, long courseId) {
        return structure(actor, courseId).modules();
    }

    @Transactional
    public ModuleView createModule(Actor actor, long courseId, ModuleInput input) {
        Course course = writable(actor, courseId);
        requireDraft(course);
        CourseModule module = course.addCourseModule();
        apply(module, input);
        return CatalogMapper.module(modules.save(module));
    }

    @Transactional
    public ModuleView updateModule(Actor actor, long id, ModuleInput input) {
        writable(actor, modules.findCourseId(id).orElseThrow(() -> ApiProblem.missing("Module")));
        CourseModule module = requireModule(id);
        apply(module, input);
        return CatalogMapper.module(module);
    }

    @Transactional
    public void deleteModule(Actor actor, long id) {
        Course course = writable(actor, modules.findCourseId(id).orElseThrow(() -> ApiProblem.missing("Module")));
        requireDraft(course);
        course.removeCourseModule(requireModule(id));
    }

    public LessonView lesson(Actor actor, long id) {
        Lesson lesson = requireLesson(id);
        access.requireContent(lesson.getModule().getCourse(), actor);
        return CatalogMapper.lesson(lesson);
    }

    public List<LessonView> lessons(Actor actor, long moduleId) {
        return module(actor, moduleId).lessons();
    }

    @Transactional
    public LessonView createLesson(Actor actor, long moduleId, LessonInput input) {
        Course course = writable(actor, modules.findCourseId(moduleId).orElseThrow(() -> ApiProblem.missing("Module")));
        if (enrollments.existsByCourseId(course.getId())) {
            throw ApiProblem.conflict("The lesson count is fixed once a student enrolls");
        }
        Lesson lesson = requireModule(moduleId).addLesson();
        apply(lesson, input);
        return CatalogMapper.lesson(lessons.save(lesson));
    }

    @Transactional
    public LessonView updateLesson(Actor actor, long id, LessonInput input) {
        writable(actor, lessons.findCourseId(id).orElseThrow(() -> ApiProblem.missing("Lesson")));
        Lesson lesson = requireLesson(id);
        apply(lesson, input);
        return CatalogMapper.lesson(lesson);
    }

    @Transactional
    public void deleteLesson(Actor actor, long id) {
        Course course = writable(actor, lessons.findCourseId(id).orElseThrow(() -> ApiProblem.missing("Lesson")));
        requireDraft(course);
        Lesson lesson = requireLesson(id);
        lesson.getModule().removeLesson(lesson);
    }

    private Course writable(Actor actor, long courseId) {
        Course course = access.lock(courseId);
        access.requireManager(course, actor);
        access.requireEditable(course);
        return course;
    }

    private static void requireDraft(Course course) {
        if (course.getStatus() != CourseStatus.DRAFT) {
            throw ApiProblem.conflict("This operation requires a draft course");
        }
    }

    private static void requireTeacherSelection(Actor actor, long teacherId) {
        if (!actor.administrator() && (actor.role() != Role.TEACHER || actor.id() != teacherId)) {
            throw ApiProblem.forbidden();
        }
    }

    private Course summary(long id) {
        return courses.fetchSummaries(List.of(id)).stream().findFirst()
                .orElseThrow(() -> ApiProblem.missing("Course"));
    }

    private User teacher(long id) {
        return users.lockById(id).filter(user -> user.isActive() && user.getRole() == Role.TEACHER)
                .orElseThrow(() -> ApiProblem.invalid("Select an active teacher"));
    }

    private Category category(long id) {
        return categories.findById(id).orElseThrow(() -> ApiProblem.missing("Category"));
    }

    private CourseModule requireModule(long id) {
        return modules.findById(id).orElseThrow(() -> ApiProblem.missing("Module"));
    }

    private Lesson requireLesson(long id) {
        return lessons.findById(id).orElseThrow(() -> ApiProblem.missing("Lesson"));
    }

    private static void apply(Course course, CourseInput input) {
        course.setTitle(input.title().strip());
        course.setDescription(input.description().strip());
        course.setDuration(input.duration());
        course.setStartDate(input.startDate());
    }

    private static void apply(CourseModule module, ModuleInput input) {
        module.setTitle(input.title().strip());
        module.setDescription(input.description().strip());
        module.setOrderIndex(input.orderIndex());
    }

    private static void apply(Lesson lesson, LessonInput input) {
        lesson.setTitle(input.title().strip());
        lesson.setContent(input.content());
        lesson.setVideoUrl(input.videoUrl());
        lesson.setOrderIndex(input.orderIndex());
    }
}
