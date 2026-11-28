# async-job-processing-rabbitmq

Два сервиса на Java 21 и Spring Boot. API кладёт задачи в RabbitMQ, обработчик через 2,5 секунды возвращает исходный текст в верхнем регистре. Статусы хранятся в памяти API и сбрасываются при его перезапуске.

## Запуск

Из папки проекта, при запущенном Docker:

```sh
docker compose up
```

На первом запуске Docker скачает образы и соберёт сервисы. Дождитесь строк `Started ApiApplication` и `Started WorkerApplication`, затем откройте второй терминал. На Windows команды с `curl` ниже можно выполнить в Git Bash.

```sh
response=$(curl -isS -w '\nPOST: %{time_total}s\n' \
  -X POST http://localhost:8080/jobs \
  -H 'Content-Type: application/json' \
  -d '{"text":"hello rabbitmq"}')
printf '%s\n' "$response"
job_path=$(printf '%s\n' "$response" | awk 'tolower($1) == "location:" {sub(/\r$/, "", $2); print $2}')
sleep 3
curl -isS "http://localhost:8080$job_path"
```

Пример ответа на POST:

```http
HTTP/1.1 202
Location: /jobs/3b239ebb-ebad-494f-96ea-cf52a5895b4f

{"id":"3b239ebb-ebad-494f-96ea-cf52a5895b4f","status":"ACCEPTED"}
```

API отвечает `202 Accepted`, как только RabbitMQ подтверждает публикацию в `tasks`. Обработка идёт отдельно. До завершения GET вернёт `ACCEPTED`, а примерно через 3 секунды для одной задачи ответ будет таким:

```http
HTTP/1.1 200

{"id":"3b239ebb-ebad-494f-96ea-cf52a5895b4f","status":"DONE","result":"HELLO RABBITMQ","completedAt":"2026-11-28T09:30:02.500Z"}
```

Для неизвестного ID API возвращает `404`. Пустой или отсутствующий `text` даёт `400`.

## Очереди и повторная доставка

Откройте [RabbitMQ Management](http://localhost:15672) и войдите с логином `jobs` и паролем `jobs`. Во вкладке **Queues and Streams** видны `tasks` (JSON с `id` и `text` от API) и `results` (событие `JobCompleted` с `id`, `result` и `completedAt` от обработчика).

[Скриншот обеих очередей](rabbitmq-queues.jpg)

Обе очереди сохраняются на диске, сообщения публикуются как persistent. Обработчик подтверждает получение задачи (ack) после того, как брокер подтвердил публикацию результата. Если обработчик погибнет до ack, RabbitMQ вернёт сообщение в очередь и доставит его снова. Это доставка **at least once**. [Документация RabbitMQ о подтверждениях](https://www.rabbitmq.com/docs/confirms)

Пока процесс обработчика жив, он хранит готовые события по ID и при дубле переотправляет сохранённое событие. После перезапуска кеш пуст, поэтому задача может выполниться повторно. Преобразование текста не меняет внешние данные, а API сохраняет первое завершение по ID, включая его `completedAt`.

## Как увидеть повторную доставку

На запущенном проекте включите паузу в 30 секунд между публикацией результата и ack:

```sh
JOBS_ACK_DELAY_MS=30000 docker compose up -d --force-recreate service-b
docker compose logs -f service-b
```

В другом терминале отправьте задачу:

```sh
curl -isS -X POST http://localhost:8080/jobs \
  -H 'Content-Type: application/json' -d '{"text":"retry me"}'
```

Как только в логе появится `Published result for job <id>` для этой задачи, выполните во втором терминале:

```sh
docker compose kill -s SIGKILL service-b
docker compose up -d --force-recreate service-b
docker compose logs service-b
```

В логе нового контейнера появится `Processing job <id> (redelivered=true)` с тем же ID. Если лог ещё пуст, повторите последнюю команду через несколько секунд. GET по этому ID сохранит результат и время первого завершения.
