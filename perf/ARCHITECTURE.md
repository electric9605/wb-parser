# Архитектура парсера отзывов

[Итоговый отчёт](REPORT.md) · [Исходный код](../src/main/java/com/example/parser/) · [Тестовый источник](Fixture.java)

## Границы системы

Парсер — модульный монолит. Контроллеры, обработчики задач, интеграция с Wildberries и доступ к H2 развёртываются одним Spring Boot JAR. Границы модулей логические: код разбит по техническим пакетам, отдельной сборки и собственной базы у каждого модуля нет. Потоки пула разделяют память одной JVM.

В обычном режиме приложение обращается к Wildberries. В профиле `perf` данные выдаёт отдельный HTTP-сервис Fixture в другой JVM. Он имитирует источник, не владеет данными парсера и не входит в рабочую поставку. Системы мониторинга работают вне процесса приложения.

```mermaid
flowchart LR
    U["Веб-интерфейс или JMeter"] --> API
    subgraph APP["Spring Boot, одна JVM"]
        API["ParseController"] --> Jobs["ParseJobService"]
        API --> Card["WildberriesCardClient"]
        API --> Query["ReviewQueryService"]
        API --> Exec["ParseJobExecutor"]
        Timer["ParseJobScheduler"] --> Exec
        Timer --> Repo["Репозитории JPA"]
        Exec --> Pool["Пул из 4 потоков"]
        Pool --> Task["ParseJobTask"]
        Task --> Parser["WildberriesReviewParser"]
        Parser --> Jobs
        Parser --> Client["WildberriesClient"]
        Parser --> Mapper["WildberriesReviewMapper"]
        Parser --> Write["BatchWriter или поштучные сервисы"]
        Parser --> Repo
        Write --> Repo
        Query --> Repo
        Jobs --> Repo
        Repo --> DB[("H2 в памяти")]
    end
    Card -->|обычный режим| WB["Wildberries"]
    Client -->|обычный режим| WB
    Client -->|perf| FX["Fixture, отдельная JVM"]
```

### Предметные области и bounded contexts

Границы выделены по смыслу данных и правилам их изменения. Они описывают текущее распределение ответственности, но не изоляцию на уровне сети или схем БД.

| Контекст | Понятия и правила | Реализация и граница |
|---|---|---|
| Управление заданиями | `ParseJob`, статус, число обработанных строк, ошибка. Идентификатор задания не равен артикулу | `ParseJobService`, `ParseJobRepository`, компоненты `concurrency`. Передают исполнителю ID, получают итог обработки |
| Получение данных маркетплейса | `nmId` определяет конкретный товар, `imtId` — группу карточек. В ответе могут быть другие товары | `WildberriesCardClient`, `WildberriesClient`, DTO внешнего ответа и `WildberriesReviewMapper`. Преобразуют внешний формат в `Review` |
| Каталог отзывов и история обнаружений | `Review` определяется тройкой источник, товар, внешний ID. `ReviewParseJob` связывает отзыв с заданием | `ReviewService`, `ReviewParseJobService`, `BatchWriter`, репозитории отзывов и связей. Одна запись отзыва может участвовать во многих заданиях |
| Выдача результатов | Представление задания и отсортированный список DTO | `ParseController`, `ReviewQueryService`, `ParseJobResponse`, `ReviewResponse`. Это сторона чтения той же модели, без отдельной копии данных |

`WildberriesReviewParser` координирует получение данных, запись и смену статусов. Граница между заданиями и отзывами проницаема: `BatchWriter` получает ссылку на `ParseJob`, а запрос выдачи проверяет его существование. Связь фиксирует факт обнаружения, но не версию текста на момент парсинга. При обновлении отзыва предыдущие задачи тоже читают актуальное содержимое.

## Выполнение задания

```mermaid
sequenceDiagram
    participant C as Клиент
    participant A as ParseController
    participant K as WildberriesCardClient
    participant J as ParseJobService
    participant E as ParseJobExecutor
    participant P as Парсер в рабочем потоке
    participant W as WildberriesClient
    participant B as BatchWriter
    participant Q as ReviewQueryService
    C->>A: POST /api/parsing/wildberries
    A->>K: Извлечь nmId и определить imtId
    K-->>A: Идентификаторы товара и группы
    A->>J: Создать PENDING
    J-->>A: Сохранённое задание
    A->>E: submit(jobId)
    par Ответ HTTP
        A-->>C: 202 и ID задания
    and Выполнение через ParseJobTask
        E-)P: parse(jobId)
        P->>J: startJob, RUNNING
        P->>W: getFeedbacks(imtId)
        alt Получен список
            W-->>P: Отзывы группы
            P->>P: Фильтрация и преобразование
            loop Пакеты до 128 строк в optimized
                P->>B: write(jobId, batch)
                alt Транзакция завершена
                    B-->>P: Пакет принят
                else RuntimeException
                    B-->>P: Ошибка
                    P->>P: Повтор через поштучные сервисы
                end
            end
            P->>J: COMPLETED или PARTIALLY_COMPLETED
        else Ошибка получения данных
            P->>J: failJob, FAILED
        end
    end
    C->>A: GET статуса до завершения
    A->>J: getJobById
    J-->>A: Состояние
    A-->>C: 200 и статус
    C->>A: GET отзывов успешной задачи
    A->>Q: getReviewsByJobId
    Q-->>A: Отсортированные DTO
    A-->>C: 200 и список
```

Опрос статуса может начаться до окончания фоновой работы. В режиме baseline вместо `BatchWriter` сразу вызываются поштучные сервисы. Отдельные ошибки преобразования или записи попадают в список ошибок. Успешные строки при этом сохраняются. Исключения до входа в основной блок обработки, например при проверке идентификаторов, не обязательно приводят к вызову `failJob`.

### Параллелизм и отказоустойчивость

- [ExecutorConfig](../src/main/java/com/example/parser/concurrency/ExecutorConfig.java) создаёт `newFixedThreadPool(4)`. Каждая задача занимает один поток `review-parser-*`. Очередь не ограничена прикладным лимитом: при длительном превышении скорости приёма над скоростью обработки растут очередь и время ожидания.
- [ParseJobExecutor](../src/main/java/com/example/parser/concurrency/ParseJobExecutor.java) выполняет атомарный `submittedJobs.add(jobId)` через `ConcurrentHashMap.newKeySet()`. Повторная отправка того же ID во время ожидания или работы пропускается. При отказе отправки ID удаляет исполнитель, при завершении — callback в `finally` у `ParseJobTask`. Это не распределённая блокировка и не дедупликация разных задач одного товара.
- `SchedulingConfig` включает планирование. [ParseJobScheduler](../src/main/java/com/example/parser/concurrency/ParseJobScheduler.java) выбирает `PENDING` через 10 секунд после предыдущей проверки. HTTP-запрос не ждёт планировщика. После перезапуска H2 в памяти не восстанавливает очередь.
- `WebClientConfig` предоставляет `WebClient`. [WildberriesClient](../src/main/java/com/example/parser/client/WildberriesClient.java) ожидает ответ через `block()`. При ошибке запроса, тайм-ауте или HTTP 5xx основного узла `feedbacks2` клиент пробует `feedbacks1`. При заданном `parser.fixture` клиент сразу обращается к Fixture без внешнего резерва, а клиент карточек возвращает `nmId` вместо сетевого поиска `imtId`.

## Хранилище и границы транзакций

Модель: `parse_jobs` 1:N `review_parse_jobs` N:1 `reviews`. Обе ссылки у `ReviewParseJob` ленивые. Идентификаторы генерируются через `IDENTITY`. В [настройках](../src/main/resources/application.yaml) отключён Open Session in View.

| Операция | Граница и последствия |
|---|---|
| `ParseJobService.createWildberriesJob` | Отдельная транзакция заканчивается до `submit`. Фоновый поток получает ID сохранённой задачи. Определение группы товара происходит раньше |
| `startJob`, `completeJob`, `partiallyCompleteJob`, `failJob` | Каждая смена состояния выполняется отдельным вызовом транзакционного сервиса. Вся задача не обёрнута в одну транзакцию, сеть не удерживает транзакцию записи |
| [BatchWriter.write](../src/main/java/com/example/parser/service/BatchWriter.java) | Одна транзакция на непустой пакет при вызове из парсера. Поиск по `IN`, выборка существующих связей, изменение управляемых сущностей, сохранение новых отзывов и связей. Ошибка времени выполнения откатывает пакет. Ранее подтверждённые пакеты сохраняются |
| [ReviewService.saveOrUpdate](../src/main/java/com/example/parser/service/ReviewService.java) | Нет общей сервисной транзакции. `saveAndFlush` вызывается через репозиторий. При конфликте вставки выполняется повторный поиск и обновление. `collectedAt` сохраняет дату первого сбора |
| `ReviewParseJobService.registerDiscovery` | Отдельная транзакция проверки и создания связи. В поштучном режиме запись отзыва и создание связи не атомарны вместе |
| `getJobById`, [ReviewQueryService.getReviewsByJobId](../src/main/java/com/example/parser/service/ReviewQueryService.java) | `readOnly = true`. При выдаче проверяется ID, связи преобразуются в DTO и сортируются в пределах метода. В optimized `@EntityGraph` загружает `review` вместе со связью |

После сбоя пакета парсер повторяет строки по одной; для объекта с уже присвоенным ID используется `retryCopy()`. `ReviewInsertListener` регистрирует увеличение счётчика в `afterCommit`, поэтому откат не учитывается как вставка. В `BatchWriter` одинаковые внешние ID внутри пакета сворачиваются, а парсер при успехе прибавляет размер исходного пакета. `reviewsCount` не служит универсальным счётчиком уникальных вставок.

### Индексы и ограничения

| Объявление в модели | Назначение |
|---|---|
| `idx_job_status(status)` | Поиск ожидающих задач планировщиком |
| `uk_review_source_product_external(source, product_id, external_id)` | Единственный отзыв с этим ключом, поиск одной записи и группы внешних ID |
| `uk_review_parse_job(review_id, parse_job_id)` | Уникальность пары отзыв — задача, включая конкурентные вставки |
| `idx_job_review(parse_job_id, review_id)` | Поиск по заданию и проверка ссылок внутри пакета. В уникальном ключе первым стоит другой столбец |

Уникальные ограничения задают инварианты, индексы дают оптимизатору пути доступа. Наличие индекса не гарантирует его использование. Оценки сложности приведены в разделе 17 [отчёта](REPORT.md).

## Мониторинг

```mermaid
flowchart LR
    J["JMeter"] -->|HTTP 8080| A["Spring MVC и парсер"]
    A --> M["Micrometer: таймеры и счётчики"]
    H["Hibernate Statistics, perf"] --> M
    V["JVM и G1"] --> M
    M --> T["Actuator 8081"]
    P["Prometheus 9090"] -->|GET /actuator/prometheus раз в секунду| T
    G["Grafana 3000"] -->|PromQL через wbprom| P
    S["run.sh"] -->|health, info, metrics, threaddump| T
    J --> F["JTL и HTML"]
    V --> R["JFR и журнал GC"]
    X["VisualVM и jcmd"] -->|локальный JMX и Attach| V
```

Стрелки для Prometheus и Grafana указывают инициатора запроса. Для отдельной серии VisualVM скрипт использует 18080 и 18081. Стандартная цель Prometheus на 8081 в этот момент не представляет профилируемую JVM.

## Распределённая трассировка

```mermaid
flowchart TD
    subgraph P["wb-parser"]
        Post["POST /api/parsing/wildberries"] --> Card["parser.card"]
        Post -->|контекст ExecutorService| Job["parser.job"]
        Job --> Start["parser.start"]
        Job --> Fetch["parser.fetch"]
        Fetch --> Get["HTTP GET, клиент"]
        Job --> Map["parser.map"]
        Job --> Save["parser.persist"]
        Job --> Finish["parser.finish"]
    end
    subgraph F["wb-fixture"]
        Server["GET /, сервер"]
    end
    Get -->|контекст HTTP| Server
    P -.->|OTLP HTTP| J["Jaeger 4318"]
    F -.->|OTLP HTTP| J
```

Сплошные стрелки — родительские связи успешной трассы, пунктир — экспорт. [Stages.time](../src/main/java/com/example/parser/monitoring/Stages.java) создаёт дочерние спаны и записывает длительность и trace ID. Java Agent передаёт контекст через пул и HTTP. В случае 503 `parser.fetch` и `parser.job` получают `ERROR`; этапов `map`, `persist`, `finish` нет. Отдельные GET статуса не входят в дерево исходного POST.

## Вариант развития, не реализован

```mermaid
flowchart LR
    C["Клиент"] --> API["API заданий"]
    API --> Jobs[("База заданий и outbox")]
    Jobs --> Relay["Публикация заданий"]
    Relay --> Bus["Очередь сообщений"]
    Bus --> W["Обработчик маркетплейса"]
    W --> WB["Внешний API"]
    W --> Reviews["Сервис отзывов"]
    Reviews --> Data[("База отзывов и связей")]
    Reviews -->|событие результата| API
    C -->|чтение| Reviews
```

Разделение имеет смысл при независимом масштабировании загрузки и чтения. Потребуются устойчивое хранение заданий, атомарная запись задания и исходящего сообщения, повторная доставка с идемпотентным обработчиком и согласование статуса после записи отзывов. Ссылку JPA между разными базами заменит ID задания. Сейчас брокера, outbox и отдельных баз нет.
