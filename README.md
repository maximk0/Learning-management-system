# Learning-management-system

Учебная платформа для публикации курсов, записи студентов, сдачи и оценивания работ, прохождения тестов, учёта прогресса и расписания. Стек: Java 17, Spring Boot 3.5, Spring Data JPA, Hibernate, PostgreSQL 15, Flyway, Spring Security и Thymeleaf. Maven Wrapper фиксирует Maven 3.9.9.

## Запуск

Нужны Docker Engine и Docker Compose v2. Для сборки вне контейнера установите JDK 17. Первый запуск загружает зависимости Maven и базовые контейнерные образы.

```sh
cp .env.example .env
```

В `.env` задайте собственные `DB_PASSWORD` и `DEMO_PASSWORD`. Демопароль должен содержать от 8 символов и занимать до 72 байт в UTF-8.

```sh
docker compose up --build --wait
```

- [Интерфейс](http://localhost:8080)
- [Swagger UI](http://localhost:8080/swagger-ui.html) и [OpenAPI JSON](http://localhost:8080/v3/api-docs)
- [Проверка готовности](http://localhost:8080/actuator/health/readiness)

Порты задаются через `APP_PORT` и `DB_PORT`. `docker compose down` сохраняет данные в volume.

Для запуска приложения через Maven или IntelliJ поднимите только БД командой `docker compose up -d --wait db`. Compose читает `.env` сам. Для Maven задайте переменные в терминале, для IntelliJ - в конфигурации запуска:

```sh
export DB_URL=jdbc:postgresql://localhost:5432/lms
export DB_USER=lms
export DB_PASSWORD='<пароль БД из .env>'
export SPRING_PROFILES_ACTIVE=demo
export DEMO_PASSWORD='<демопароль из .env>'
./mvnw spring-boot:run
```

Если порт `5432` занят локальным PostgreSQL, задайте `DB_PORT=55432` в `.env`, повторите запуск сервиса `db` и укажите порт `55432` в `DB_URL`. Имя базы в конце URL должно совпадать с `DB_NAME`.

При ошибке `role "lms" does not exist` проверьте хост и порт в `DB_URL`, а также пользователя, с которым был создан том. Образ PostgreSQL создаёт роль из `DB_USER` только при первой инициализации пустого тома. Для существующей базы укажите её пользователя в `DB_USER` и соответствующий пароль в `DB_PASSWORD`.

| Профиль | Назначение |
| --- | --- |
| `dev` | Профиль по умолчанию. Отключает кеширование шаблонов. |
| `demo` | Один раз заполняет БД демонстрационными данными в одной транзакции. |
| `test` | Включает статистику Hibernate. Интеграционные тесты поднимают свой PostgreSQL через Testcontainers. |

Для HTTPS установите `SESSION_COOKIE_SECURE=true`. В демо есть `admin@demo.example`, `teacher@demo.example`, `student@demo.example` и `student2@demo.example`. Пароль берётся из `DEMO_PASSWORD` при создании данных. Первичного администратора вне демо нужно подготовить в БД с паролем BCrypt. Публичная регистрация создаёт только студента.

## Учебный сценарий

1. Администратор создаёт категорию и преподавателя через API. Преподаватель создаёт курс с модулями и уроками, задаёт домашнюю работу, добавляет вопросы и варианты, публикует тест и курс.
2. Студент входит, открывает курс в каталоге и записывается. Со страницы урока он сдаёт решение и отмечает урок завершённым.
3. Студент запускает тест из модуля и сдаёт ответы до дедлайна. Результат доступен в кабинете.
4. Преподаватель открывает **Grade submissions** на странице своего курса и выставляет оценку и комментарий. Студент проверяет оценку в кабинете.
5. После завершения всех уроков студент оставляет отзыв через API. Отписка убирает курс из активного списка и сохраняет учебную историю.

Демо содержит курс **Hibernate and JPA** с двумя модулями, занятиями, прогрессом, отзывом и двумя решениями. Первый студент может пройти тест, второй может открыть готовый результат.

## API

Маршруты ниже отсчитываются от `/api`. Схемы DTO и методы перечислены в Swagger.

| Задача | Маршруты |
| --- | --- |
| Пользователи и профиль | `/users/register`, `/users`, `/users/{id}`, `/users/{id}/profile` |
| Справочники | `/categories`, `/tags` и ресурсы по ID |
| Курсы | `/courses`, `/courses/{id}`, `/courses/{id}/structure`, `/courses/{id}/tags`, `/courses/{id}/publish`, `/courses/{id}/archive` |
| Модули и уроки | `/courses/{id}/modules`, `/modules/{id}`, `/modules/{id}/lessons`, `/lessons/{id}` |
| Запись | `/courses/{id}/enrollments`, `/enrollments/{id}`, `/enrollments/{id}/cancel`, `/me/enrollments`, `/me/courses` |
| Прогресс, отзывы, расписание | `/lessons/{id}/completion`, `/courses/{id}/progress`, `/courses/{id}/reviews`, `/courses/{id}/my-review`, `/courses/{id}/sessions` и занятия по ID |
| Домашние работы | `/lessons/{id}/assignments`, `/assignments/{id}`, `/assignments/{id}/submissions`, `/submissions/{id}`, `/submissions/{id}/grade`, `/me/submissions` |
| Редактор тестов | `/modules/{id}/quiz`, `/quizzes/{id}`, `/quizzes/{id}/questions`, `/questions/{id}`, `/questions/{id}/options`, `/options/{id}`, `/quizzes/{id}/publish`, `/quizzes/{id}/unpublish` |
| Прохождение тестов | `/quizzes/{id}/play`, `/quizzes/{id}/attempts`, `/quiz-submissions/{id}`, `/quiz-submissions/{id}/submit`, `/me/quiz-submissions` |

Создание возвращает 201 с `Location`. Удаление возвращает 204. Запрос с неверными данными получает 400, без входа - 401, при отсутствии прав или CSRF - 403, для отсутствующего или скрытого ресурса - 404, при конфликте - 409. Объект ошибки содержит `code`, `message`, `fieldErrors`, `timestamp` и `requestId`.

Для изменяющих запросов нужна cookie сессии и CSRF-токен. После входа получите новый токен. Пример с curl и jq:

```sh
base=http://localhost:8080
jar=$(mktemp)
token=$(curl -fsS -c "$jar" "$base/api/csrf" | jq -r .token)
curl -sS -b "$jar" -c "$jar" -o /dev/null -w '%{http_code}\n' \
  --data-urlencode 'username=student@demo.example' \
  --data-urlencode "password=$DEMO_PASSWORD" --data-urlencode "_csrf=$token" "$base/login"
token=$(curl -fsS -b "$jar" -c "$jar" "$base/api/csrf" | jq -r .token)
curl -fsS "$base/api/courses?search=hibernate&page=0&size=10&sort=startDate"
course_id=1 # Подставьте ID из ответа каталога.
curl -fsS -b "$jar" -H "X-CSRF-TOKEN: $token" -X POST "$base/api/courses/$course_id/enrollments"
curl -fsS -b "$jar" "$base/api/courses/$course_id/structure"
rm -f "$jar"
```

Для Swagger войдите через `/login` в том же браузере и введите токен из `GET /api/csrf` в поле **csrf** диалога **Authorize**. Браузер приложит сессионную cookie.

Примеры JSON: решение `{"content":"Use a fetch join"}`, оценка `{"score":0,"feedback":"Revise the fetch plan"}`, ответы `{"answers":[{"questionId":1,"optionIds":[2,3]}]}`. Каталог принимает `categoryId`, `teacherId`, `tagId`, `search`, `page`, `size`, `sort` и `descending`. Поля сортировки: `title`, `startDate`, `duration`, `id`.

## Модель и правила

| Пакет | Сущности |
| --- | --- |
| `users` | `User` и `Profile` связаны 1:1. |
| `catalog` | `Course` ссылается на `Category` и преподавателя, содержит `CourseModule` и `Lesson`. `Tag` связан с курсом через M:N. |
| `learning` | `Enrollment` связывает студента и курс. `LessonProgress` хранит завершение урока, `CourseReview` - отзыв студента, `CourseSession` - событие курса. |
| `assignments` | `Assignment` связан с уроком, `Submission` - с заданием и студентом. |
| `quizzes` | У модуля до одного `Quiz`, который содержит `Question` и `AnswerOption`. `QuizSubmission` хранит попытку, `QuizAnswer` связывает её вопрос с выбранными вариантами. |

- Flyway создаёт схему, Hibernate проверяет её через `ddl-auto=validate`. Общие справочники и пользователи защищены внешними ключами. Уникальные ограничения защищают связи, попытки, решения, отзывы и порядок дочерних элементов.
- Список курсов запрашивает страницу идентификаторов в SQL, затем загружает преподавателей, категории и теги одним запросом. Структура курса загружает модули и уроки раздельно. При выключенном OSIV сервисы формируют DTO в транзакции.
- Для публикации в курсе нужен хотя бы один модуль с уроком в каждом модуле. Удалить можно черновик без записей, его содержимое удаляется каскадно. Курс с историей можно архивировать. Архив закрыт для новых записей, прогресса, решений и попыток.
- Повторная запись возвращает существующую запись. После отмены она реактивируется с тем же ID. После первой записи число уроков фиксируется. Завершение курса означает завершение всех уроков. Создать один отзыв может студент с активной записью и завершённым курсом.
- Длительность курса задаётся в днях, лимит теста - в минутах. Сроки и события хранятся как `Instant` в UTC, дата начала курса - как `LocalDate`. Сдача разрешена до дедлайна включительно. Для расписания используются полуоткрытые интервалы `[startsAt, endsAt)`.
- Оценка решения лежит в диапазоне от 0 до `maxScore`. `null` означает ожидание оценки. После первой оценки максимум фиксируется. Триггеры PostgreSQL защищают оценку и максимум при прямой записи в БД.
- Студенту доступна одна попытка на тест. Вопросы открываются после её запуска. Один балл даёт точное совпадение набора ответов. Просроченная отправка сохраняет `EXPIRED` и возвращает 409. Совпадающий повтор возвращает сохранённый результат. Перед редактированием опубликованный тест нужно снять с публикации, это возможно до первой попытки.
- Операции записи в пределах курса сериализуются блокировкой строки курса, включая проверку пересечений расписания. `@Version` защищает обновления на уровне ORM.

## Проверки

```sh
./mvnw verify
./mvnw -Dtest=QuizRulesTest test
python3 scripts/check-style.py
python3 scripts/smoke.py --compose
```

Для `verify` нужен Docker Engine. Интеграционные тесты используют PostgreSQL 15.15 в Testcontainers, чистые миграции Flyway и реальные транзакции. MockMvc проверяет HTTP и шаблоны. ORM-тесты проверяют каскады, отложенную загрузку, фиксированное число запросов и SQL-пагинацию.

Проверка стиля и smoke используют стандартную библиотеку Python 3. Smoke собирает образ, поднимает отдельный Compose-проект, проходит учебный сценарий, перезапускает приложение и БД и проверяет данные с тем же volume. Скрипт удаляет ресурсы своего проекта. GitHub Actions запускает эти проверки без публикации образа.

Интерфейс поддерживает учебные действия и оценивание. Редактирование контента и справочников доступно через API. Вложения, почта, платежи и внешние интеграции в проект не входят.
