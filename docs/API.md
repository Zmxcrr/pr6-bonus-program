# HTTP API

Тело запроса и ответа — JSON UTF-8. Все операции возвращают HTTP 200,
включая точный повтор operationId. При повторе возвращается исходный `balance`,
который мог измениться с тех пор; актуальное значение даёт GET balance.

| Метод | URL | Тело |
| --- | --- | --- |
| GET | `/health` | нет |
| GET | `/users/{userId}/balance` | нет |
| POST | `/operations/accruals` | operationId, userId, orderId |
| POST | `/operations/spends` | operationId, userId, orderId, points |
| POST | `/operations/refunds` | operationId, userId, orderId |

Начисление: `{"operationId":"earn-1","userId":"demo","orderId":"purchase-1"}`.
Списание: `{"operationId":"spend-1","userId":"demo","orderId":"checkout-1","points":40}`.
Возврат: `{"operationId":"refund-1","userId":"demo","orderId":"purchase-1"}`.

Успешный ответ операции:

```json
{"operationId":"earn-1","kind":"ACCRUE","userId":"demo","orderId":"purchase-1","delta":50,"balance":50}
```

Баланс: `{"userId":"demo","balance":50}`.
Ошибка: `{"error":{"code":"ORDER_LIMIT","message":"Points exceed 30% of the order total"}}`.

| HTTP | Причины |
| --- | --- |
| 400 | INVALID_REQUEST, INVALID_ID — неверный JSON, типы или поля |
| 403 | WRONG_USER — заказ принадлежит другому пользователю |
| 404 | NOT_FOUND, ORDER_NOT_FOUND |
| 405 | METHOD_NOT_ALLOWED |
| 409 | OPERATION_CONFLICT, ORDER_ALREADY_PROCESSED, INVALID_ORDER_STATUS, NO_ACCRUAL |
| 413 | BODY_TOO_LARGE — тело больше 16 KiB |
| 415 | UNSUPPORTED_MEDIA_TYPE |
| 422 | INVALID_POINTS, ORDER_LIMIT, INSUFFICIENT_BALANCE |
| 502 | ORDER_CONTRACT, ORDER_SERVICE_UNAVAILABLE |
| 503 | DATABASE_UNAVAILABLE |
| 504 | ORDER_SERVICE_TIMEOUT |

`points` — целое JSON-число. Идентификаторы: `[A-Za-z0-9_-]{1,128}`.
Дополнительные поля входных запросов отклоняются. Деньги не принимаются от клиента:
все сведения о заказе запрашиваются у Order Service.

## Order Service

Запрос: `GET /orders/{orderId}`, заголовок `Accept: application/json`.
Ответ 200 содержит строки `orderId`, `userId`, `totalAmount`, `bonusPaid` и `status`.
Допустимые статусы: `CREATED`, `PAID`, `REFUNDED`, `CANCELLED`.
Поля суммы — десятичные строки с двумя знаками, до 9 999 999 999.99 включительно;
`bonusPaid <= totalAmount`. orderId должен совпадать с запрошенным.
Новые поля ответа допустимы. Неизвестный статус, отсутствующие поля, null,
неверные типы и отрицательные суммы приводят к ORDER_CONTRACT.

404 означает неизвестный заказ. Прочие HTTP-ошибки, обрыв соединения и timeout
не должны менять баланс или занимать operationId.
