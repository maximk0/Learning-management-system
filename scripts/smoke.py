#!/usr/bin/env python3
"""Exercise an isolated Compose deployment and verify its data after restart."""
import argparse
from datetime import datetime, timedelta, timezone
from http.cookiejar import CookieJar
import json
import os
from pathlib import Path
import secrets
import subprocess
import sys
import urllib.error
import urllib.parse
import urllib.request

ROOT = Path(__file__).resolve().parents[1]


def check(condition, message):
    if not condition:
        raise RuntimeError(message)


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, request, response, code, message, headers, url):
        return None


class Client:
    def __init__(self, base):
        self.base = base
        self.opener = urllib.request.build_opener(NoRedirect(), urllib.request.HTTPCookieProcessor(CookieJar()))
        self.token = None

    def request(self, method, path, status=200, body=None, form=None, csrf=True):
        headers = {}
        if csrf and self.token and method not in ("GET", "HEAD"):
            headers[self.token["headerName"]] = self.token["token"]
        data = None
        if body is not None:
            data = json.dumps(body).encode("utf-8")
            headers["Content-Type"] = "application/json"
        if form is not None:
            data = urllib.parse.urlencode(form).encode("utf-8")
            headers["Content-Type"] = "application/x-www-form-urlencoded"
        request = urllib.request.Request(self.base + path, data, headers, method=method)
        try:
            response = self.opener.open(request, timeout=20)
        except urllib.error.HTTPError as failure:
            response = failure
        with response:
            payload = response.read()
            check(response.code == status, f"{method} {path}: expected HTTP {status}, received {response.code}")
            if status == 201:
                check(response.headers.get("Location", "").startswith("/api/"), f"{path}: missing Location")
            content_type = response.headers.get_content_type()
            if payload and (content_type == "application/json" or content_type.endswith("+json")):
                return json.loads(payload)
            return payload.decode("utf-8")

    def sign_in(self, email, password):
        self.token = self.request("GET", "/api/csrf")
        self.request("POST", "/login", 302, form={
            "username": email,
            "password": password,
            self.token["parameterName"]: self.token["token"],
        })
        self.token = self.request("GET", "/api/csrf")
        check("Dashboard" in self.request("GET", "/dashboard"), "Login did not establish a browser session")


def demo_user(base, role, password):
    client = Client(base)
    client.sign_in(f"{role}@demo.example", password)
    return client


def run_scenario(base, password):
    public = Client(base)
    check("Course catalog" in public.request("GET", "/"), "Catalog is unavailable")
    readiness = public.request("GET", "/actuator/health/readiness")
    check(isinstance(readiness, dict) and readiness.get("status") == "UP", "Readiness endpoint did not return status UP")
    check(public.request("GET", "/api/users", 401)["code"] == "UNAUTHENTICATED", "API authentication is missing")
    teacher = demo_user(base, "teacher", password)
    student = demo_user(base, "student", password)
    admin = demo_user(base, "admin", password)
    teacher_id = next(user["id"] for user in admin.request("GET", "/api/users") if user["email"] == "teacher@demo.example")
    category = next(item["id"] for item in public.request("GET", "/api/categories") if item["name"] == "ORM")
    now = datetime.now(timezone.utc)
    course = teacher.request("POST", "/api/courses", 201, {
        "title": "Smoke course", "description": "Learn and evaluate JPA associations.",
        "categoryId": category, "teacherId": teacher_id, "duration": 7, "startDate": now.date().isoformat(),
    })
    course_id = course["id"]
    course_path = f"/api/courses/{course_id}"
    student.request("GET", course_path, 404)
    module = teacher.request("POST", course_path + "/modules", 201, {
        "title": "Persistence", "description": "Transaction boundaries", "orderIndex": 0,
    })["id"]
    lesson = teacher.request("POST", f"/api/modules/{module}/lessons", 201, {
        "title": "Associations", "content": "A profile has one user.", "orderIndex": 0,
    })["id"]
    assignment = teacher.request("POST", f"/api/lessons/{lesson}/assignments", 201, {
        "title": "Explain a fetch plan", "description": "Name two ORM fetch strategies.",
        "dueDate": (now + timedelta(days=1)).isoformat(), "maxScore": 10,
    })["id"]
    quiz = teacher.request("POST", f"/api/modules/{module}/quiz", 201, {
        "title": "Fetching", "timeLimit": 10,
    })["id"]
    quiz_path = f"/api/quizzes/{quiz}"
    answers = []
    for position, kind in enumerate(("SINGLE_CHOICE", "MULTIPLE_CHOICE")):
        question = teacher.request("POST", quiz_path + "/questions", 201, {
            "text": f"Select the correct options for {kind}.", "type": kind, "orderIndex": position,
        })["id"]
        options = []
        for order, correct in enumerate((True, False) if position == 0 else (True, True, False)):
            option = teacher.request("POST", f"/api/questions/{question}/options", 201, {
                "text": f"Option {order + 1}", "correct": correct, "orderIndex": order,
            })["id"]
            if correct:
                options.append(option)
        answers.append({"questionId": question, "optionIds": options})
    check(teacher.request("POST", quiz_path + "/publish")["status"] == "PUBLISHED", "Quiz did not publish")
    teacher.request("POST", course_path + "/sessions", 201, {
        "title": "ORM workshop", "startsAt": (now + timedelta(days=1)).isoformat(),
        "endsAt": (now + timedelta(days=1, hours=1)).isoformat(), "location": "Room JPA",
    })
    check(teacher.request("POST", course_path + "/publish")["status"] == "PUBLISHED", "Course did not publish")
    student.request("POST", course_path + "/enrollments", 403, csrf=False)
    enrollment = student.request("POST", course_path + "/enrollments", 201)["id"]
    check(student.request("POST", course_path + "/enrollments")["id"] == enrollment, "Duplicate enrollment")
    structure = student.request("GET", course_path + "/structure")
    check(structure["modules"][0]["lessons"][0]["id"] == lesson, "Incomplete course structure")
    solution_path = f"/api/assignments/{assignment}/submissions"
    solution = student.request("POST", solution_path, 201, {"content": "Use an entity graph or a fetch join."})
    check(solution["score"] is None, "An unmarked solution has a score")
    student.request("POST", solution_path, 409, {"content": "Duplicate"})
    submission_path = f"/api/submissions/{solution['id']}"
    check(teacher.request("PUT", submission_path + "/grade", body={
        "score": 9, "feedback": "Explain when each approach is appropriate.",
    })["score"] == 9, "Grade was not saved")
    check(student.request("GET", submission_path)["score"] == 9, "Student cannot read the grade")
    student.request("GET", quiz_path + "/play", 409)
    attempt = student.request("POST", quiz_path + "/attempts", 201)["id"]
    student_quiz = student.request("GET", quiz_path + "/play")
    for question in student_quiz["questions"]:
        check(set(question) == {"id", "text", "type", "options"}, "Editor fields exposed to student")
        for option in question["options"]:
            check(set(option) == {"id", "text"}, "Answer key exposed to student")
    result_path = f"/api/quiz-submissions/{attempt}"
    result = student.request("POST", result_path + "/submit", body={"answers": answers})
    check((result["status"], result["score"], result["maxScore"]) == ("COMPLETED", 2, 2), "Quiz score is incorrect")
    check(student.request("POST", result_path + "/submit", body={"answers": answers}) == result, "Quiz replay changed result")
    first_mark = student.request("PUT", f"/api/lessons/{lesson}/completion")["id"]
    check(student.request("PUT", f"/api/lessons/{lesson}/completion")["id"] == first_mark, "Duplicate lesson completion")
    check(student.request("GET", course_path + "/progress")["completed"], "Course was not completed")
    student.request("POST", course_path + "/my-review", 201, {"rating": 5, "comment": "Clear examples."})
    check(public.request("GET", course_path + "/sessions")[0]["title"] == "ORM workshop", "Schedule was not saved")
    check(public.request("GET", course_path + "/reviews")[0]["rating"] == 5, "Review was not saved")
    check(student.request("POST", f"/api/enrollments/{enrollment}/cancel")["status"] == "CANCELLED", "Cancellation failed")
    check(not any(item["id"] == enrollment for item in student.request("GET", "/api/me/enrollments")), "Cancelled enrollment is active")
    demo = public.request("GET", "/api/courses?search=Hibernate")
    check(demo["totalElements"] == 1, "Expected one demo course")
    return submission_path, result_path, demo["content"][0]["id"]


def run_compose():
    project = "lms-smoke-" + secrets.token_hex(6)
    env = os.environ.copy()
    env.update({
        "DB_NAME": "lms", "DB_USER": "lms", "DB_PASSWORD": secrets.token_hex(24), "DB_PORT": "0",
        "APP_PORT": "0", "SPRING_PROFILES_ACTIVE": "demo", "DEMO_PASSWORD": secrets.token_hex(24),
        "SESSION_COOKIE_SECURE": "false",
    })

    def compose(*args, capture=False, required=True):
        return subprocess.run(["docker", "compose", "-p", project, *args], cwd=ROOT, env=env,
                              text=True, capture_output=capture, check=required, timeout=900)

    def address():
        port = compose("port", "app", "8080", capture=True).stdout.strip().rsplit(":", 1)[1]
        return f"http://127.0.0.1:{port}"

    try:
        compose("up", "--build", "--wait", "--wait-timeout", "120")
        submission, result, original_demo = run_scenario(address(), env["DEMO_PASSWORD"])
        compose("stop")
        compose("up", "--wait", "--wait-timeout", "120")
        base = address()
        student = demo_user(base, "student", env["DEMO_PASSWORD"])
        check(student.request("GET", submission)["score"] == 9, "Grade disappeared after restart")
        check(student.request("GET", result)["score"] == 2, "Quiz result disappeared after restart")
        demo = Client(base).request("GET", "/api/courses?search=Hibernate")
        check(demo["totalElements"] == 1 and demo["content"][0]["id"] == original_demo, "Demo seed changed after restart")
        print("Smoke passed on a clean database and after restarting both services.")
    finally:
        compose("down", "--volumes", "--remove-orphans", "--rmi", "local", required=False)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--compose", action="store_true", required=True)
    parser.parse_args()
    try:
        run_compose()
    except (RuntimeError, OSError, ValueError, KeyError, subprocess.SubprocessError) as failure:
        print(f"Smoke failed: {failure}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
