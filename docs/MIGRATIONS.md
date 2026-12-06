# Миграции PostgreSQL через Flyway

Схема управляется только Flyway. Kotlin-код не выполняет CREATE TABLE.
Spring Boot запускает миграции до готовности HTTP API и проверяет их контрольные суммы.

- `src/main/resources/db/migration/V1__create_bonus_accounts.sql` — счета пользователей.
- `src/main/resources/db/migration/V2__create_bonus_operations.sql` — журнал операций,
  внешний ключ, допустимые типы и уникальность операции по заказу.
- `flyway_schema_history` — применённые версии и контрольные суммы.

Новые изменения оформляются следующим файлом `V3__description.sql` и далее.
Применённые V1/V2 не редактируются. `schema.sql` и автоматическая генерация Hibernate
не используются. На пустой базе достаточно обычного `docker compose up -d --build --wait`.

## Обновление БД от первоначальной версии проекта

У прежней реализации уже есть `bonus_accounts` и `bonus_operations`, но нет истории Flyway.
Автоматический baseline по умолчанию выключен. Для этой известной схемы подготовлен
явный переход с baseline 0: V1/V2 учитывают существующие таблицы и не удаляют данные.

1. Сохранить резервную копию (`pg_dump`) и проверить, что это БД первоначального
   проекта, а не другая непустая схема.
2. Однократно запустить с `FLYWAY_BASELINE_ON_MIGRATE=true`, baseline-version уже задан 0.
3. Проверить версии 1 и 2, счета, баланс и записи операций.
4. Пересоздать приложение с обычной конфигурацией (baseline снова false).

PowerShell:

```powershell
$env:FLYWAY_BASELINE_ON_MIGRATE = 'true'
docker compose up -d --build --wait
Remove-Item Env:FLYWAY_BASELINE_ON_MIGRATE
docker compose up -d --wait
```

Не применять этот режим к произвольной существующей БД: `IF NOT EXISTS` не исправляет
несовместимую структуру её старых таблиц. Контракт перехода проверяется на отдельном
историческом SQL-fixture в `FlywayMigrationTest`.

## Проверки

Тесты создают отдельные схемы в тестовой PostgreSQL и проверяют:
чистый запуск V1/V2, отсутствие повторного применения, обновление V1 → V2
с сохранением счёта и принятие старой схемы с сохранением баланса и журнала.
Рабочий Docker volume не удаляется.
