package edu.lms.demo;

import edu.lms.assignments.dto.AssignmentDtos.AssignmentInput;
import edu.lms.assignments.dto.AssignmentDtos.GradeInput;
import edu.lms.assignments.dto.AssignmentDtos.SubmissionInput;
import edu.lms.assignments.service.AssignmentService;
import edu.lms.catalog.dto.CatalogDtos.*;
import edu.lms.catalog.service.CatalogService;
import edu.lms.catalog.service.TaxonomyService;
import edu.lms.common.security.Actor;
import edu.lms.learning.dto.LearningDtos.ReviewInput;
import edu.lms.learning.dto.LearningDtos.SessionInput;
import edu.lms.learning.service.LearningService;
import edu.lms.learning.service.ScheduleService;
import edu.lms.quizzes.dto.QuizDtos.*;
import edu.lms.quizzes.entity.QuestionType;
import edu.lms.quizzes.service.QuizAttemptService;
import edu.lms.quizzes.service.QuizAuthoringService;
import edu.lms.users.dto.UserDtos.ProfileInput;
import edu.lms.users.entity.Role;
import edu.lms.users.entity.User;
import edu.lms.users.repository.UserRepository;
import edu.lms.users.service.UserService;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("demo")
public class DemoData implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final UserRepository users;
    private final UserService userService;
    private final PasswordEncoder encoder;
    private final TaxonomyService taxonomy;
    private final CatalogService catalog;
    private final LearningService learning;
    private final ScheduleService schedule;
    private final AssignmentService assignments;
    private final QuizAuthoringService authoring;
    private final QuizAttemptService attempts;
    private final Clock clock;
    private final String password;

    public DemoData(JdbcTemplate jdbc, UserRepository users, UserService userService, PasswordEncoder encoder,
                    TaxonomyService taxonomy, CatalogService catalog, LearningService learning,
                    ScheduleService schedule, AssignmentService assignments, QuizAuthoringService authoring,
                    QuizAttemptService attempts, Clock clock, @Value("${lms.demo.password}") String password) {
        this.jdbc = jdbc;
        this.users = users;
        this.userService = userService;
        this.encoder = encoder;
        this.taxonomy = taxonomy;
        this.catalog = catalog;
        this.learning = learning;
        this.schedule = schedule;
        this.assignments = assignments;
        this.authoring = authoring;
        this.attempts = attempts;
        this.clock = clock;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        if (password.isBlank() || password.length() < 8 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("DEMO_PASSWORD must contain at least 8 characters and fit in 72 UTF-8 bytes");
        }
        if (jdbc.update("insert into demo_seed(dataset) values (?) on conflict do nothing", "orm-course-v1") == 0) {
            return;
        }
        Actor admin = user("Demo Administrator", "admin@demo.example", Role.ADMIN);
        Actor teacher = user("Alex Morgan", "teacher@demo.example", Role.TEACHER);
        Actor student = user("Sam Rivera", "student@demo.example", Role.STUDENT);
        Actor second = user("Jamie Chen", "student2@demo.example", Role.STUDENT);
        userService.createProfile(teacher, teacher.id(), new ProfileInput("Teaches persistence and transactions.", null));

        Named category = taxonomy.createCategory(admin, new NameInput("ORM"));
        Named java = taxonomy.createTag(admin, new NameInput("Java"));
        Named hibernate = taxonomy.createTag(admin, new NameInput("Hibernate"));
        long course = catalog.create(teacher, new CourseInput("Hibernate and JPA",
                "Map Java objects to PostgreSQL and control how related data is loaded.", category.id(), teacher.id(),
                14, LocalDate.now(clock))).id();
        catalog.setTags(teacher, course, new TagsInput(Set.of(java.id(), hibernate.id())));
        long mapping = catalog.createModule(teacher, course,
                new ModuleInput("Mapping", "Entities, identifiers and associations.", 0)).id();
        long fetching = catalog.createModule(teacher, course,
                new ModuleInput("Fetching", "Loading related data inside transactions.", 1)).id();
        long identifiers = lesson(teacher, mapping, "Entity identifiers", "Every entity has an identifier.", 0);
        long relationships = lesson(teacher, mapping, "Associations", "Map shared references without remove cascades.", 1);
        long lazy = lesson(teacher, fetching, "Lazy loading", "Choose which associations each use case needs.", 0);

        Instant start = clock.instant().plus(1, ChronoUnit.DAYS);
        schedule.create(teacher, course, new SessionInput("Query planning workshop", start,
                start.plus(1, ChronoUnit.HOURS), "Room JPA-101", null));
        long homework = assignments.create(teacher, lazy, new AssignmentInput("Explain the fetch plan",
                "Describe how to load lessons for two modules in a bounded number of queries.",
                start.plus(7, ChronoUnit.DAYS), 10)).id();

        long quiz = authoring.create(teacher, fetching, new QuizInput("Hibernate fetch plans", 15)).id();
        long single = authoring.createQuestion(teacher, quiz,
                new QuestionInput("What is safe to access after closing the persistence context?",
                        QuestionType.SINGLE_CHOICE, 0)).id();
        long safe = option(teacher, single, "A DTO assembled inside the transaction", true, 0);
        option(teacher, single, "An uninitialized lazy collection", false, 1);
        long multiple = authoring.createQuestion(teacher, quiz, new QuestionInput("Which options can control fetching?",
                QuestionType.MULTIPLE_CHOICE, 1)).id();
        long graph = option(teacher, multiple, "An entity graph", true, 0);
        long join = option(teacher, multiple, "A JPQL fetch join", true, 1);
        option(teacher, multiple, "Changing the entity's primary key", false, 2);
        authoring.publish(teacher, quiz);
        catalog.publish(teacher, course);

        learning.enroll(student, course);
        learning.enroll(second, course);
        assignments.submit(student, homework, new SubmissionInput("Fetch all module IDs, then load their lessons."));
        long graded = assignments.submit(second, homework,
                new SubmissionInput("Load course modules and module lessons in separate fetch queries.")).id();
        assignments.grade(teacher, graded, new GradeInput(9, "Explain how this avoids fetching two bags together."));
        long attempt = attempts.start(second, quiz).attempt().id();
        attempts.submit(second, attempt, new SubmitInput(List.of(
                new AnswerInput(single, List.of(safe)), new AnswerInput(multiple, List.of(graph, join)))));
        learning.completeLesson(student, identifiers);
        for (long id : List.of(identifiers, relationships, lazy)) {
            learning.completeLesson(second, id);
        }
        learning.createReview(second, course, new ReviewInput(5, "The fetch plan examples made the SQL easier to follow."));
    }

    private Actor user(String name, String email, Role role) {
        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setRole(role);
        user.setActive(true);
        user.setPasswordHash(encoder.encode(password));
        return new Actor(users.save(user).getId(), role);
    }

    private long lesson(Actor teacher, long module, String title, String content, int order) {
        return catalog.createLesson(teacher, module, new LessonInput(title, content, null, order)).id();
    }

    private long option(Actor teacher, long question, String text, boolean correct, int order) {
        return authoring.createOption(teacher, question, new OptionInput(text, correct, order)).id();
    }
}
