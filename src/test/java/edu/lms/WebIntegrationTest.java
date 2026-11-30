package edu.lms;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import edu.lms.assignments.dto.AssignmentDtos.SubmissionInput;
import edu.lms.catalog.dto.CatalogDtos.LessonInput;
import edu.lms.learning.dto.LearningDtos.SessionInput;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;

class WebIntegrationTest extends PlatformTestSupport {
    @Test
    void authenticationCsrfAndValidationUseConsistentJsonErrors() throws Exception {
        mvc.perform(get("/api/users")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.timestamp").exists()).andExpect(jsonPath("$.requestId").isNotEmpty());
        MockHttpSession session = login("student");
        mvc.perform(get("/api/users").session(session)).andExpect(status().isForbidden());
        long course = course().course();
        mvc.perform(post("/api/courses/{id}/enrollments", course).session(session)).andExpect(status().isForbidden());
        var token = csrf(session);
        mvc.perform(post("/api/users/register").session(session)
                        .header(token.get("headerName").asText(), token.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"email\":\"bad\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.name").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists()).andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void publicRegistrationOnlyCreatesStudents() throws Exception {
        MockHttpSession session = new MockHttpSession();
        var token = csrf(session);
        mvc.perform(post("/api/users/register").session(session)
                        .header(token.get("headerName").asText(), token.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"New user","email":"new@example.test","password":"long-password","role":"ADMIN"}
                                """))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/users/register").session(session)
                        .header(token.get("headerName").asText(), token.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"New user","email":"new@example.test","password":"long-password"}
                                """))
                .andExpect(status().isCreated()).andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.role").value("STUDENT")).andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void studentQuizNeverDisclosesTheAnswerKey() throws Exception {
        Fixture course = course();
        QuizFixture quiz = quiz(course);
        learning.enroll(student, course.course());
        var session = login("student");
        mvc.perform(get("/api/quizzes/{id}/play", quiz.id()).session(session)).andExpect(status().isConflict());
        attempts.start(student, quiz.id());
        mvc.perform(get("/api/quizzes/{id}/play", quiz.id()).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].options[0].text").exists())
                .andExpect(jsonPath("$.questions[0].options[0].correct").doesNotExist())
                .andExpect(jsonPath("$.questions[0].options[0].isCorrect").doesNotExist())
                .andExpect(jsonPath("$.questions[0].orderIndex").doesNotExist());
        mvc.perform(get("/api/quizzes/{id}/questions", quiz.id()).session(session)).andExpect(status().isForbidden());
    }

    @Test
    void nestedResourceRejectsIdFromAnotherCourse() throws Exception {
        long course = course().course();
        long foreign = course("Foreign course").course();
        long id = schedule.create(teacher, course, new SessionInput("Workshop", NOW,
                NOW.plusSeconds(60), "Room", null)).id();
        var session = login("teacher");
        var token = csrf(session);
        mvc.perform(delete("/api/courses/{courseId}/sessions/{id}", foreign, id).session(session)
                        .header(token.get("headerName").asText(), token.get("token").asText()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void uiChecksAccessAndEscapesLessonAndSubmissionText() throws Exception {
        Fixture course = course();
        catalog.updateLesson(teacher, course.lesson(),
                new LessonInput("Isolation", "<script>alert('lesson')</script>", null, 0));
        long assignment = homework(course);
        learning.enroll(student, course.course());
        assignments.submit(student, assignment, new SubmissionInput("<script>alert('submission')</script>"));
        schedule.create(teacher, course.course(), new SessionInput("Workshop", NOW, NOW.plusSeconds(60), "Room", null));
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(content().string(containsString("Course catalog")));
        mvc.perform(get("/courses/{id}", course.course())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Workshop")));
        mvc.perform(get("/login")).andExpect(status().isOk()).andExpect(content().string(containsString("_csrf")));
        mvc.perform(get("/dashboard")).andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", endsWith("/login")));
        var studentSession = login("student");
        mvc.perform(get("/learn/lessons/{id}", course.lesson()).session(studentSession)).andExpect(status().isOk())
                .andExpect(content().string(containsString("&lt;script&gt;")))
                .andExpect(content().string(not(containsString("<script>alert"))));
        mvc.perform(get("/teach/courses/{id}/submissions", course.course()).session(studentSession))
                .andExpect(status().isForbidden());
        mvc.perform(get("/teach/courses/{id}/submissions", course.course()).session(login("teacher")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("&lt;script&gt;")));
        mvc.perform(get("/learn/assignments/{id}", assignment).session(login("other-student")))
                .andExpect(status().isForbidden());
    }
}
