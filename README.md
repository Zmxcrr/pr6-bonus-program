# Практическая работа 6 — TDD, вариант 4

Бонусная программа интернет-магазина на **Spring Boot 3.5.16, Kotlin 2.2.20, JDK 21 и PostgreSQL 17**.
Сервис начисляет 5% от денежной части заказа, позволяет оплатить бонусами до 30%
стоимости в пределах баланса и отменяет начисление при возврате.
Повторные запросы не изменяют баланс повторно. Один бонус равен одной денежной единице.

SQL-миграции находятся в `src/main/resources/db/migration/` и применяются Flyway
автоматически при запуске. Изменения схемы добавляются новой миграцией;
применённые файлы не редактируются.

## Запуск через Docker

Нужны Docker Engine / Docker Desktop с Linux-контейнерами и Docker Compose v2.
Локальные JDK, Gradle и PostgreSQL для этого способа не нужны.
Зависимости скачиваются автоматически при первой сборке; требуется интернет.

```sh
docker compose up -d --build --wait
curl http://localhost:8080/health
```

API: `http://localhost:8080`, демонстрационный Order Service: `http://localhost:8081`.
Оба порта опубликованы только на localhost, PostgreSQL приложения наружу не опубликована.
Остановка: `docker compose down`. Бонусный баланс сохраняется в volume `bonus-data`.
Демонстрационный Order Service хранит отметки возвратов в памяти.

Полный прогон тестов в отдельном Compose-проекте и отдельной временной PostgreSQL:

```sh
docker compose -f compose.test.yaml up --build --abort-on-container-exit --exit-code-from tests
docker compose -f compose.test.yaml down
```

Первую команду считать успешной только при коде завершения 0 и `BUILD SUCCESSFUL`.
Тестовая БД использует tmpfs; данные приложения тесты не трогают.
Порт 55432 должен быть свободен. Отчёт из завершённого контейнера можно получить до `down`:

```sh
docker compose -f compose.test.yaml cp tests:/workspace/build/reports/tests/test ./test-report
```

## Локальный запуск тестов

Нужны JDK 21 и Docker. Зависимости загружает Gradle Wrapper.

```sh
docker compose -f compose.test.yaml up -d --wait test-db
./gradlew test
```

В Windows используйте `./gradlew.bat test`.

## Тесты

| Уровень | Каталог | Команда | Что подтверждается |
| --- | --- | --- | --- |
| Unit | `src/test/kotlin/io/github/zmxcrr/bonus/unit` | `./gradlew unitTest` | Чистые расчёты, округление и границы списания |
| API | `src/test/kotlin/io/github/zmxcrr/bonus/api` | `./gradlew apiTest` | Spring MVC/Tomcat, PostgreSQL, операции, ошибки, конкуренция и SQL-миграции |
| Contract | `src/test/kotlin/io/github/zmxcrr/bonus/contract` | `./gradlew contractTest` | Реальный HTTP-адаптер Order Service, формат и семантика ответов, timeout/404/500 |
| System | `src/test/kotlin/io/github/zmxcrr/bonus/system` | `./gradlew systemTest` | Отдельные процессы Spring Boot и stub, сеть, PostgreSQL, полный цикл и перезапуск |

Полный набор тестов: `./gradlew test`. Перед запуском необходимо поднять `test-db`.
Всего 23 теста на четырёх уровнях. HTML-отчёты: `build/reports/tests/`.

## Результаты проверки

Итоговый коммит: `d58e70297706907294a109f1153bcf02e5adbf67`.
Код совпадает с проверенной веткой второго PR.

- Исполняемый Spring Boot JAR успешно собран.
- Все 23 теста прошли: 0 ошибок и падений.
- Сборка и тесты успешно выполнены в Docker.
- Проверены бонусные операции, повторные запросы и сохранение данных после перезапуска.
- Демонстрационный сценарий: баланс 50 → 10 → −40; повтор возврата баланс не меняет.

## Демонстрация

В примерах используется пользователь `demo-demo`. Чтобы повторить сценарий с чистыми
операциями, замените суффикс `demo` во всех идентификаторах на новый одинаковый суффикс.
В PowerShell вызывайте `curl.exe`; либо используйте [скрипт Demo.ps1](scripts/Demo.ps1).

```sh
curl -H 'Content-Type: application/json' -d '{"operationId":"earn-demo","userId":"demo-demo","orderId":"purchase-demo"}' http://localhost:8080/operations/accruals
curl -H 'Content-Type: application/json' -d '{"operationId":"spend-demo","userId":"demo-demo","orderId":"checkout-demo","points":40}' http://localhost:8080/operations/spends
curl -X POST http://localhost:8081/demo/refund/purchase-demo
curl -H 'Content-Type: application/json' -d '{"operationId":"refund-demo","userId":"demo-demo","orderId":"purchase-demo"}' http://localhost:8080/operations/refunds
curl http://localhost:8080/users/demo-demo/balance
```

Баланс последовательно: **50 → 10 → −40**. Повтор любого запроса с тем же operationId
возвращает исходный результат операции без нового изменения баланса. Если тело
изменилось, возвращается 409. Актуальный баланс запрашивается отдельным GET.

## Pull request и история TDD

| Порядок | Ветка / цель | Примеры red → green |
| --- | --- | --- |
| [PR №1](https://github.com/Zmxcrr/pr6-bonus-program/pull/1) | Начисление, списание, баланс, PostgreSQL, идемпотентность | `283f27e` → `83b9bd8`; `a04decf` → `ad8b6fe` |
| [PR №2](https://github.com/Zmxcrr/pr6-bonus-program/pull/2) | Возврат, Spring Boot API, Flyway, контракт Order Service и системные проверки | `17e9876` → `5034e84`; `9cb00a8` → `c71070d` |

## CI и ограничения

Workflow: [`.github/workflows/tests.yml`](.github/workflows/tests.yml).
Запускает четыре уровня тестов с PostgreSQL при изменениях PR и push в main.
Проверки [второго PR](https://github.com/Zmxcrr/pr6-bonus-program/actions/runs/47969235931)
и [итоговой main](https://github.com/Zmxcrr/pr6-bonus-program/actions/runs/47969701045)
успешно завершены.

Возврат может привести к отрицательному балансу. Начисление доступно для `PAID`,
списание — для `CREATED`, возврат — для `REFUNDED`. Повтор той же операции
по заказу запрещён даже с новым `operationId`.

Для демонстрации используется заглушка Order Service.
