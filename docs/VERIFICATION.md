# Проверка Spring Boot / Flyway, 6 декабря 2026

Проверенный коммит реализации: `94174a74ac9867ed4be1a26c70884d311b1dcf89`.
Стек: Spring Boot 3.5.16, Kotlin 2.2.20, PostgreSQL 17, Flyway 11.7.2.
Namespace: `io.github.zmxcrr.bonus`.

- Локально `gradle test bootJar`: 23 теста, 0 failures/errors, исполняемый Boot JAR собран.
- Полный Docker-прогон: exit code 0, `BUILD SUCCESSFUL` (53 секунды).
  В JUnit XML — 23 теста, 0 failures, 0 errors.
- Все 20 первоначальных тестов сохранены. HTTP-проверки используют Spring MVC/Tomcat,
  system-тест запускает отдельные процессы нового Spring Boot приложения и stub.
- FlywayMigrationTest (3 теста): чистая установка и повторный запуск V1/V2,
  обновление V1 → V2 с балансом 120, явное принятие legacy со счётом и журналом.
- Перед обновлением рабочего Docker volume сохранён pg_dump. До и после baseline 0:
  1 счёт, 3 операции, сумма балансов -40. В истории: BASELINE 0, SQL 1 и SQL 2.
- Повторный запуск с baseline-on-migrate=false успешен, те же данные сохранены.
- Из чистого checkout коммита `94174a7` выполнены Docker-сборка и полный набор:
  exit code 0, `BUILD SUCCESSFUL`, JUnit XML: 23 теста, 0 ошибок/падений.
- После обновления `scripts/Demo.ps1` подтвердил прежний сценарий 50 → 10 → -40,
  повтор возврата не меняет баланс; `/health` возвращает UP.
- GitHub push, PR и запуск Actions не выполнялись по указанию пользователя.

## Историческая проверка первоначальной версии (submission-v1)

Проверено в Docker Desktop, Linux-контейнеры, PostgreSQL 17-alpine.

1. `docker compose -f compose.test.yaml up --abort-on-container-exit --exit-code-from tests`
   завершилась с кодом 0 и `BUILD SUCCESSFUL`.
2. JUnit XML: **20 тестов, 0 failures, 0 errors**:
   RulesTest — 4, BonusServiceTest — 7, RefundTest — 2, HttpApiTest — 3,
   OrderContractTest — 3, LifecycleTest — 1.
3. `docker compose up -d --build --wait`: db, order-stub и app имеют статус healthy.
4. `scripts/Demo.ps1`: баланс 50 → 10 → -40; повтор возврата оставляет -40.
5. System-тест проверяет сохранение баланса и точные повторы начисления, списания
   и возврата после остановки и запуска нового JVM-процесса приложения.
6. `git diff --check` не обнаружил ошибок whitespace.

Первая попытка Docker-сборки встретила сетевую ошибку TLS при загрузке одной библиотеки.
Повторная сборка прошла; проверки TLS не отключались.
В Windows исправлено хранение логов дочерних процессов; повторный systemTest прошёл.

Workflow настроен, но успешный GitHub Actions run пока не подтверждён.
Настоящие PR требуют загрузки после подтверждения пользователя.
