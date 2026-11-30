package edu.lms;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.http.HttpStatus.*;

import edu.lms.catalog.dto.CatalogDtos.*;
import edu.lms.catalog.entity.Course;
import edu.lms.catalog.entity.CourseModule;
import edu.lms.catalog.entity.CourseStatus;
import edu.lms.quizzes.dto.QuizDtos.QuizInput;
import edu.lms.users.dto.UserDtos.*;
import edu.lms.users.entity.Role;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import java.util.Set;
import org.hibernate.LazyInitializationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class CatalogIntegrationTest extends PlatformTestSupport {
    @PersistenceContext EntityManager entityManager;

    @Test
    void freshPostgresHasAllMappedEntitiesAndFlywayHistory() {
        assertThat(entityManagerFactory.getMetamodel().getEntities()).hasSize(18);
        assertThat(jdbc.queryForObject("select count(*) from flyway_schema_history where success", Long.class))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject("select version()", String.class)).contains("PostgreSQL 15.");
    }

    @Test
    void userCrudNormalizesEmailAndRestrictsDeletionWithHistory() {
        var user = users.create(admin, new CreateUser("Alex", "ALEX@example.test", PASSWORD, Role.STUDENT));
        assertThat(users.get(admin, user.id()).email()).isEqualTo("alex@example.test");
        assertProblem(CONFLICT, () -> users.register(new Registration("Duplicate", "alex@example.test", PASSWORD)));
        users.update(admin, user.id(), new UpdateUser("Alex Smith", user.email(), Role.STUDENT, false));
        assertThat(users.get(admin, user.id()).active()).isFalse();
        assertThat(users.get(admin, user.id()).name()).isEqualTo("Alex Smith");
        users.delete(admin, user.id());
        assertProblem(NOT_FOUND, () -> users.get(admin, user.id()));
        learning.enroll(student, course().course());
        assertThatThrownBy(() -> users.delete(admin, student.id())).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void profileCrudAndDatabaseOneToOne() {
        var profile = users.createProfile(student, student.id(), new ProfileInput("A bio", null));
        assertThat(users.profile(student, student.id()).id()).isEqualTo(profile.id());
        assertProblem(CONFLICT, () -> users.createProfile(student, student.id(), new ProfileInput(null, null)));
        assertThatThrownBy(() -> jdbc.update("insert into profiles(user_id, version) values (?, 0)", student.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertProblem(FORBIDDEN, () -> users.profile(anotherStudent, student.id()));
        users.setProfile(student, student.id(), new ProfileInput("Updated", null));
        assertThat(users.profile(student, student.id()).bio()).isEqualTo("Updated");
        users.deleteProfile(student, student.id());
        assertProblem(NOT_FOUND, () -> users.profile(student, student.id()));
    }

    @Test
    void taxonomyCrudAndInUseConstraints() {
        long course = draft("ORM");
        long shared = taxonomy.createTag(admin, new NameInput("Shared")).id();
        catalog.setTags(teacher, course, new TagsInput(Set.of(shared)));
        assertThat(taxonomy.updateTag(admin, shared, new NameInput("Updated")).name()).isEqualTo("Updated");
        assertThat(taxonomy.updateCategory(admin, category, new NameInput("Data")).name()).isEqualTo("Data");
        assertThatThrownBy(() -> taxonomy.deleteTag(admin, shared)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> taxonomy.deleteCategory(admin, category)).isInstanceOf(DataIntegrityViolationException.class);
        catalog.delete(teacher, course);
        assertThat(taxonomy.tag(shared).name()).isEqualTo("Updated");
        taxonomy.deleteTag(admin, shared);
        taxonomy.deleteCategory(admin, category);
        assertThat(taxonomy.categories()).isEmpty();
        assertThat(taxonomy.tags()).isEmpty();
        assertThat(users.get(teacher, teacher.id()).active()).isTrue();
    }

    @Test
    void savingAggregateSetsOwnersAndPreservesOrderAfterFlushAndClear() {
        long courseId = draft("Cascade");
        transactions.executeWithoutResult(status -> {
            Course course = entityManager.find(Course.class, courseId);
            CourseModule last = course.addCourseModule();
            last.setTitle("Last");
            last.setDescription("Second module");
            last.setOrderIndex(4);
            CourseModule first = course.addCourseModule();
            first.setTitle("First");
            first.setDescription("First module");
            first.setOrderIndex(1);
            var lesson = first.addLesson();
            lesson.setTitle("Lesson");
            lesson.setContent("Lesson text");
            lesson.setOrderIndex(0);
            entityManager.flush();
            entityManager.clear();
            Course loaded = entityManager.find(Course.class, courseId);
            assertThat(loaded.getModules()).extracting(CourseModule::getTitle).containsExactly("First", "Last");
            assertThat(loaded.getModules().get(0).getLessons().get(0).getModule().getCourse().getId())
                    .isEqualTo(courseId);
        });
        assertThatThrownBy(() -> jdbc.update("""
                insert into lessons (version, module_id, title, content, order_index) values (0, -1, 'x', 'x', 0)
                """)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void courseCrudDraftRulesAndDependentContentDeletion() {
        long id = draft("Draft");
        assertProblem(CONFLICT, () -> catalog.publish(teacher, id));
        assertProblem(NOT_FOUND, () -> catalog.course(null, id));
        assertProblem(BAD_REQUEST, () -> catalog.create(admin, courseInput("Invalid teacher", student.id())));
        assertProblem(FORBIDDEN, () -> catalog.update(otherTeacher, id, courseInput("Unauthorized", otherTeacher.id())));
        assertThat(catalog.update(teacher, id, courseInput("Changed", teacher.id())).title()).isEqualTo("Changed");
        long module = catalog.createModule(teacher, id, new ModuleInput("Part", "Content", 0)).id();
        long lesson = catalog.createLesson(teacher, module, new LessonInput("First", "Content", null, 0)).id();
        var quiz = quiz(new Fixture(id, module, lesson));
        homework(new Fixture(id, module, lesson));
        assertThat(quiz.id()).isPositive();
        catalog.delete(teacher, id);
        assertThat(count("courses")).isZero();
        assertThat(count("course_modules")).isZero();
        assertThat(count("lessons")).isZero();
        assertThat(count("assignments")).isZero();
        assertThat(count("quizzes")).isZero();
        assertThat(count("answer_options")).isZero();
    }

    @Test
    void moduleAndLessonUpdatesPersistAndRemoveOrphans() {
        long id = draft("Editable");
        long module = catalog.createModule(teacher, id, new ModuleInput("Original module", "Content", 0)).id();
        long lesson = catalog.createLesson(teacher, module, new LessonInput("Original lesson", "Content", null, 0)).id();
        catalog.updateModule(teacher, module, new ModuleInput("Updated module", "Content", 1));
        catalog.updateLesson(teacher, lesson, new LessonInput("Updated lesson", "New text", null, 1));
        var loaded = catalog.structure(teacher, id).modules().get(0);
        assertThat(loaded.title()).isEqualTo("Updated module");
        assertThat(loaded.lessons().get(0).content()).isEqualTo("New text");
        catalog.deleteLesson(teacher, lesson);
        assertThat(catalog.module(teacher, module).lessons()).isEmpty();
        catalog.deleteModule(teacher, module);
        assertThat(catalog.structure(teacher, id).modules()).isEmpty();
    }

    @Test
    void oneQuizPerModuleAndUniqueSiblingOrderAreEnforced() {
        Fixture course = course();
        long quiz = authoring.create(teacher, course.module(), new QuizInput("One quiz", 5)).id();
        assertThat(authoring.moduleQuiz(teacher, course.module()).id()).isEqualTo(quiz);
        assertProblem(CONFLICT, () -> authoring.create(teacher, course.module(), new QuizInput("Duplicate quiz", 5)));
        assertThatThrownBy(() -> jdbc.update("""
                insert into quizzes(version, module_id, title, time_limit, status) values(0, ?, 'x', 5, 'DRAFT')
                """, course.module())).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> catalog.createLesson(teacher, course.module(), new LessonInput("Duplicate", "Content", null, 0)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(count("lessons")).isEqualTo(1);
    }

    @Test
    void unfetchedCollectionFailsAfterPersistenceContextCloses() {
        Fixture fixture = course();
        Course detached = transactions.execute(status -> {
            entityManager.clear();
            Course course = courseRepository.findById(fixture.course()).orElseThrow();
            assertThat(entityManagerFactory.getPersistenceUnitUtil().isLoaded(course, "modules")).isFalse();
            return course;
        });
        assertThatThrownBy(() -> detached.getModules().size()).isInstanceOf(LazyInitializationException.class);
    }

    @Test
    void structureAssemblesDetachedDtoInThreeQueries() {
        Fixture fixture = course();
        long draft = draft("Two modules");
        long first = catalog.createModule(teacher, draft, new ModuleInput("First", "Content", 0)).id();
        long second = catalog.createModule(teacher, draft, new ModuleInput("Second", "Content", 1)).id();
        catalog.createLesson(teacher, first, new LessonInput("One", "Content", null, 0));
        catalog.createLesson(teacher, second, new LessonInput("Two", "Content", null, 0));
        resetStatistics();
        Structure single = catalog.structure(teacher, fixture.course());
        assertThat(single.modules().get(0).lessons()).hasSize(1);
        assertThat(statements()).isEqualTo(3);
        resetStatistics();
        Structure multiple = catalog.structure(teacher, draft);
        assertThat(multiple.modules()).extracting(module -> module.lessons().get(0).title()).containsExactly("One", "Two");
        assertThat(statements()).isEqualTo(3);
    }

    @Test
    void listPaginatesInSqlAndFetchesSharedReferencesWithoutNPlusOne() {
        long shared = taxonomy.createTag(admin, new NameInput("JPA")).id();
        for (String title : List.of("Same", "Same", "Same", "Same", "Same", "Same")) {
            Fixture item = course(title);
            catalog.setTags(teacher, item.course(), new TagsInput(Set.of(shared)));
        }
        draft("Same draft");
        resetStatistics();
        CoursePage small = catalog.page(null, "same", category, teacher.id(), shared, 0, 2, "title", false);
        assertThat(small.content()).hasSize(2);
        assertThat(small.totalElements()).isEqualTo(6);
        assertThat(statements()).isEqualTo(3);
        assertThat(sql.statements()).anySatisfy(statement ->
                assertThat(statement.toLowerCase(java.util.Locale.ROOT)).containsAnyOf("fetch first", "limit"));
        resetStatistics();
        CoursePage larger = catalog.page(null, "Same", category, teacher.id(), shared, 0, 4, "title", false);
        assertThat(larger.content()).hasSize(4).allSatisfy(item -> {
            assertThat(item.tags()).extracting(Named::name).containsExactly("JPA");
            assertThat(item.status()).isEqualTo(CourseStatus.PUBLISHED);
        });
        assertThat(statements()).isEqualTo(3);
        assertThat(larger.content().subList(0, 2)).isEqualTo(small.content());
        assertThat(catalog.page(null, "same", category, teacher.id(), shared, 1, 2, "title", false).content())
                .isEqualTo(larger.content().subList(2, 4));
    }
}
