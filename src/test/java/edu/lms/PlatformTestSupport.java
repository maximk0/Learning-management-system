package edu.lms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.lms.assignments.dto.AssignmentDtos.AssignmentInput;
import edu.lms.assignments.service.AssignmentService;
import edu.lms.catalog.dto.CatalogDtos.*;
import edu.lms.catalog.repository.CourseRepository;
import edu.lms.catalog.service.CatalogService;
import edu.lms.catalog.service.TaxonomyService;
import edu.lms.common.api.ApiProblem;
import edu.lms.common.security.Actor;
import edu.lms.learning.service.LearningService;
import edu.lms.learning.service.ScheduleService;
import edu.lms.quizzes.dto.QuizDtos.*;
import edu.lms.quizzes.entity.QuestionType;
import edu.lms.quizzes.service.QuizAttemptService;
import edu.lms.quizzes.service.QuizAuthoringService;
import edu.lms.users.dto.UserDtos.CreateUser;
import edu.lms.users.entity.Role;
import edu.lms.users.entity.User;
import edu.lms.users.repository.UserRepository;
import edu.lms.users.service.UserService;
import jakarta.persistence.EntityManagerFactory;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest(classes = {LmsApplication.class, PlatformTestSupport.TestBeans.class})
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class PlatformTestSupport {
    static final String PASSWORD = "test-password-123";
    static final Instant NOW = Instant.parse("2025-10-01T12:00:00Z");

    private static final class Database {
        private static final PostgreSQLContainer<?> POSTGRES = start();

        private static PostgreSQLContainer<?> start() {
            PostgreSQLContainer<?> container = new PostgreSQLContainer<>("postgres:15.15-bookworm");
            container.start();
            return container;
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", Database.POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", Database.POSTGRES::getUsername);
        registry.add("spring.datasource.password", Database.POSTGRES::getPassword);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository userRepository;
    @Autowired CourseRepository courseRepository;
    @Autowired PasswordEncoder passwords;
    @Autowired UserService users;
    @Autowired TaxonomyService taxonomy;
    @Autowired CatalogService catalog;
    @Autowired LearningService learning;
    @Autowired ScheduleService schedule;
    @Autowired AssignmentService assignments;
    @Autowired QuizAuthoringService authoring;
    @Autowired QuizAttemptService attempts;
    @Autowired MutableClock clock;
    @Autowired TransactionTemplate transactions;
    @Autowired EntityManagerFactory entityManagerFactory;
    @Autowired SqlCapture sql;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    Actor admin;
    Actor teacher;
    Actor otherTeacher;
    Actor student;
    Actor anotherStudent;
    long category;

    @org.junit.jupiter.api.BeforeEach
    void fixtures() {
        jdbc.execute("truncate users, categories, tags restart identity cascade");
        clock.set(NOW);
        User bootstrap = new User();
        bootstrap.setName("Admin");
        bootstrap.setEmail("admin@example.test");
        bootstrap.setRole(Role.ADMIN);
        bootstrap.setPasswordHash(passwords.encode(PASSWORD));
        bootstrap.setActive(true);
        admin = new Actor(userRepository.save(bootstrap).getId(), Role.ADMIN);
        teacher = account("Teacher", "teacher", Role.TEACHER);
        otherTeacher = account("Other teacher", "other-teacher", Role.TEACHER);
        student = account("Student", "student", Role.STUDENT);
        anotherStudent = account("Other student", "other-student", Role.STUDENT);
        category = taxonomy.createCategory(admin, new NameInput("Databases")).id();
    }

    Actor account(String name, String address, Role role) {
        return new Actor(users.create(admin, new CreateUser(name, address + "@example.test", PASSWORD, role)).id(), role);
    }

    CourseInput courseInput(String title, long teacherId) {
        return new CourseInput(title, "Course description", category, teacherId, 5, LocalDate.now(clock));
    }

    long draft(String title) {
        return catalog.create(teacher, courseInput(title, teacher.id())).id();
    }

    Fixture course() {
        return course("Transactions");
    }

    Fixture course(String title) {
        long course = draft(title);
        long module = catalog.createModule(teacher, course, new ModuleInput("Persistence", "Transactions and isolation", 0)).id();
        long lesson = catalog.createLesson(teacher, module,
                new LessonInput("Isolation", "Concurrent actions use consistent data.", null, 0)).id();
        catalog.publish(teacher, course);
        return new Fixture(course, module, lesson);
    }

    long homework(Fixture fixture) {
        return assignments.create(teacher, fixture.lesson(), new AssignmentInput("Explain isolation",
                "Write a short explanation", NOW.plusSeconds(60), 10)).id();
    }

    QuizFixture quiz(Fixture fixture) {
        long quiz = authoring.create(teacher, fixture.module(), new QuizInput("Isolation levels", 2)).id();
        long single = authoring.createQuestion(teacher, quiz, new QuestionInput("Choose one", QuestionType.SINGLE_CHOICE, 0)).id();
        long singleRight = option(single, "Correct", true, 0);
        long singleWrong = option(single, "Incorrect", false, 1);
        long multiple = authoring.createQuestion(teacher, quiz,
                new QuestionInput("Choose all", QuestionType.MULTIPLE_CHOICE, 1)).id();
        long first = option(multiple, "First correct option", true, 0);
        long second = option(multiple, "Second correct option", true, 1);
        long wrong = option(multiple, "Wrong option", false, 2);
        authoring.publish(teacher, quiz);
        return new QuizFixture(quiz, single, singleRight, singleWrong, multiple, first, second, wrong);
    }

    long option(long question, String text, boolean correct, int order) {
        return authoring.createOption(teacher, question, new OptionInput(text, correct, order)).id();
    }

    void assertProblem(HttpStatus expected, Runnable operation) {
        assertThatThrownBy(operation::run).isInstanceOfSatisfying(ApiProblem.class,
                problem -> assertThat(problem.status()).isEqualTo(expected));
    }

    long count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Long.class);
    }

    void resetStatistics() {
        entityManagerFactory.getCache().evictAll();
        entityManagerFactory.unwrap(SessionFactory.class).getStatistics().clear();
        sql.clear();
    }

    long statements() {
        return entityManagerFactory.unwrap(SessionFactory.class).getStatistics().getPrepareStatementCount();
    }

    MockHttpSession login(String name) throws Exception {
        MockHttpSession session = new MockHttpSession();
        JsonNode token = csrf(session);
        mvc.perform(post("/login").session(session).param("username", name + "@example.test")
                        .param("password", PASSWORD).param(token.get("parameterName").asText(), token.get("token").asText()))
                .andExpect(status().is3xxRedirection());
        return session;
    }

    JsonNode csrf(MockHttpSession session) throws Exception {
        return json.readTree(mvc.perform(get("/api/csrf").session(session)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    <T> List<T> concurrently(Callable<T> first, Callable<T> second) throws Exception {
        var gate = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> {
                gate.await(10, TimeUnit.SECONDS);
                return first.call();
            });
            var b = pool.submit(() -> {
                gate.await(10, TimeUnit.SECONDS);
                return second.call();
            });
            return List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    record Fixture(long course, long module, long lesson) {}

    record QuizFixture(long id, long single, long singleRight, long singleWrong,
                       long multiple, long first, long second, long wrong) {
        SubmitInput correctAnswers() {
            return new SubmitInput(List.of(
                    new AnswerInput(single, List.of(singleRight)), new AnswerInput(multiple, List.of(second, first))));
        }
    }

    @TestConfiguration
    static class TestBeans {
        @Bean
        @Primary
        MutableClock controlledTime() {
            return new MutableClock();
        }

        @Bean
        SqlCapture sqlCapture() {
            return new SqlCapture();
        }

        @Bean
        HibernatePropertiesCustomizer statementInspector(SqlCapture capture) {
            return properties -> properties.put(AvailableSettings.STATEMENT_INSPECTOR, capture);
        }
    }

    static class MutableClock extends Clock {
        private final AtomicReference<Instant> instant = new AtomicReference<>(NOW);

        void set(Instant time) {
            instant.set(time);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant(), zone);
        }

        @Override
        public Instant instant() {
            return instant.get();
        }
    }

    static class SqlCapture implements StatementInspector {
        private final java.util.concurrent.ConcurrentLinkedQueue<String> statements =
                new java.util.concurrent.ConcurrentLinkedQueue<>();

        @Override
        public String inspect(String statement) {
            statements.add(statement);
            return statement;
        }

        void clear() {
            statements.clear();
        }

        List<String> statements() {
            return List.copyOf(statements);
        }
    }
}
