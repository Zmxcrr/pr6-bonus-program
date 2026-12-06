# Проверка 6 декабря 2026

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
