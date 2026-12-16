# Как повторить эксперимент

Команды выполняются из корня проекта в разных вкладках Terminal. Нужны JDK 21, Apache JMeter 5.6.3 в PATH, Python 3.11+ и curl. Для первой сборки Maven скачивает зависимости. На MacBook использованы Prometheus и Grafana 13.4.0 из Homebrew, для трассировки — Jaeger 1.65.0 и Java Agent 2.26.0. Ручной пример с Prometheus 2.55.1 и Grafana 11.5.2 относится к стенду Linux.

[Итоговый отчёт](REPORT.md) · [Таблицы MacBook](results/macos/) · [Архив Linux](LINUX.md)

## Нагрузка и метрики

**macOS (Homebrew, Grafana 13.4.0):** вместо шагов 1 и 2 из корня проекта запустить `bash perf/monitor-macos.sh`. Скрипт использует уже готовый Prometheus на `127.0.0.1:9090` или запускает свой. При выходе по Ctrl+C останавливает только запущенные им процессы. Данные сохраняются в `perf/runs/`.

При первом запуске нужен интернет: `GF_PLUGINS_PREINSTALL_SYNC=prometheus` устанавливает плагин до создания `wbprom`. [Дашборд WB Parser](http://127.0.0.1:3000/d/wb-perf/wb) загружается автоматически. Если вкладка была открыта до установки плагина, перезагрузить страницу. До появления запросов и задач часть панелей может показывать `No data`; для SQL нужен профиль `perf`.

1. Запустить Prometheus. В интерфейсе http://127.0.0.1:9090/targets цель parser станет UP после запуска JVM.

```bash
prometheus --config.file=perf/prometheus.yml --web.listen-address=127.0.0.1:9090
```

2. Из корня проекта запустить отдельный экземпляр Grafana. В переменной GRAFANA_HOME указать каталог распакованного дистрибутива с папкой conf. Для существующей установки можно импортировать perf/dashboards/parser.json с источником uid wbprom и URL http://127.0.0.1:9090.

```bash
export GRAFANA_HOME="$HOME/grafana-v11.5.2"
export WB_DASHBOARDS="$PWD/perf/dashboards"
export GF_PATHS_PROVISIONING="$PWD/perf/provisioning"
export GF_SERVER_HTTP_ADDR=127.0.0.1
export GF_ANALYTICS_CHECK_FOR_UPDATES=false GF_ANALYTICS_CHECK_FOR_PLUGIN_UPDATES=false
export GF_ANALYTICS_REPORTING_ENABLED=false GF_PLUGINS_PREINSTALL_DISABLED=true
"$GRAFANA_HOME/bin/grafana" server --homepath "$GRAFANA_HOME"
```

3. Остановить обычный парсер и освободить 8080, 8081 и 8099. Запустить сравнение. Для работы без мониторинга можно сразу выполнить этот шаг.

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21) # только macOS
# Если системный python3 старее 3.11, а в Homebrew установлен python@3.14:
# export PATH="$(brew --prefix python@3.14)/libexec/bin:$PATH"
bash perf/run.sh
```

Скрипт собирает проект, запускает локальный источник и две JVM по очереди. Результаты сохраняются в `perf/runs` с отметкой времени. В http://127.0.0.1:3000/d/wb-perf/wb выбрать интервал опыта. В Grafana расчёт rate использует окно 5 с, поэтому короткие пики сглажены. Гистограмма времени парсинга доступна по запросу

```promql
histogram_quantile(0.95, sum by (variant, le) (rate(parser_duration_seconds_bucket[5s])))
```

JMeter использует реальные маршруты приложения на 8080. Запускать план только с профилем `perf`, иначе приложение отправит запросы к Wildberries. Скрипт создаёт HTML в `before/html` и `after/html` каталога запуска. Для пересчёта своей серии передать `python3 perf/analyze.py` путь к полному каталогу запуска в `perf/runs`. Без аргумента скрипт обращается к архиву Linux и перезаписывает его CSV. Для просмотра старой серии Linux выполнить `jmeter -g perf/results/after/load.jtl -o target/jmeter-after` и открыть `index.html` из новой папки.

## JMH

```bash
./mvnw test-compile dependency:build-classpath -Dmdep.outputFile=target/classpath.txt
java -Xmx384m -XX:ActiveProcessorCount=4 \
  -cp "target/classes:target/test-classes:$(cat target/classpath.txt)" \
  org.openjdk.jmh.Main MappingBenchmark -prof gc -rf csv -rff target/jmh.csv
```

## VisualVM и дампы

На MacBook с VisualVM 2.2.2 в `/Applications` после `./mvnw package`:

```bash
bash perf/profile-macos.sh
```

Скрипт использует библиотеки VisualVM без графического интерфейса. Нужны
свободные порты 8099, 18080 и 18081. Приложение на 8080 можно оставить.
В `perf/runs/visualvm-*/{before,after}` появятся `cpu.tsv`, `threads.txt`,
`parser.hprof`, `heap.csv` и данные JMeter. Снимки HPROF хранить локально.
Для другой установки задать `VISUALVM_HOME` до каталога с `visualvm/modules`.

Во время нагрузки открыть ParserApplication в VisualVM 2.2. В Monitor сравнить CPU, Heap и GC, в Threads найти review-parser. Для профиля методов открыть Sampler, нажать CPU, прогнать сценарий и остановить сбор. В таблице различать Self Time и Total Time. Для воспроизведения анализа JFR можно выполнить `jfr print --events jdk.ExecutionSample --stack-depth 48 путь_к_записи.jfr`.

Снять Thread Dump во вкладке Threads. Альтернатива через Actuator и JDK приведена ниже. Подставить PID из jcmd. Дамп памяти снимать после измерений, поскольку он может вызвать Full GC.

```bash
curl -fsS http://127.0.0.1:8081/actuator/threaddump >target/threads.json
jcmd -l
jcmd PID Thread.print >target/threads.txt
jcmd PID GC.heap_dump "$PWD/target/parser.hprof"
```

Открыть HPROF в VisualVM через File, Load. В Summary посмотреть Classes by Size of Instances, затем в Objects отсортировать классы по Size и перейти к экземплярам и ссылкам. Для проверки удержания объектов сравнить два снимка после одинаковых циклов. Не публиковать дампы с данными приложения. В отчёте приведена только сводка.

## Трассировка

### Автоматическая проверка на macOS Apple Silicon

После `./mvnw package` из корня проекта в первой вкладке Terminal:

```bash
set -e
tools="$PWD/perf/runs/trace-tools"
mkdir -p "$tools"
cd "$tools"
base=https://github.com/jaegertracing/jaeger/releases/download/v1.65.0
dist=jaeger-1.65.0-darwin-arm64
curl -fsSL "$base/$dist.tar.gz" -o "$dist.tar.gz"
tar -xzf "$dist.tar.gz" "$dist/jaeger-all-in-one"
curl -fsSL https://repo.maven.apache.org/maven2/io/opentelemetry/javaagent/opentelemetry-javaagent/2.26.0/opentelemetry-javaagent-2.26.0.jar -o otel.jar
shasum -a 256 -c <<'CHECKSUMS'
f49cf360091f71388eb1af7204925f7440c9ba8d27cb4fef0c1af4bafb671204  jaeger-1.65.0-darwin-arm64/jaeger-all-in-one
6e34aa8971a9e5d3918a5ff50e847d54c7d0b48a07318d2fbbbe086a7d9eec06  otel.jar
CHECKSUMS
"$dist/jaeger-all-in-one" --collector.otlp.enabled=true \
  --admin.http.host-port=127.0.0.1:14269 \
  --collector.grpc-server.host-port=127.0.0.1:14250 \
  --collector.http-server.host-port=127.0.0.1:14268 \
  --collector.otlp.grpc.host-port=127.0.0.1:4317 \
  --collector.otlp.http.host-port=127.0.0.1:4318 \
  --query.grpc-server.host-port=127.0.0.1:16685 \
  --query.http-server.host-port=127.0.0.1:16686
```

Во второй вкладке из корня проекта:

```bash
python3 perf/trace-local.py perf/runs/trace-tools/otel.jar
```

Скрипт запускает Fixture и приложение с агентом на тех же портах, что
`profile-macos.sh`, поэтому запускать их по очереди. Он проверяет две
успешные задачи и одну с 503, сохраняет JSON в `perf/runs/traces-*/`,
выводит идентификаторы трасс и завершает обе тестовые JVM. Открыть
[Jaeger](http://127.0.0.1:16686), выбрать `wb-parser` и операцию
`POST /api/parsing/wildberries`. [Результаты MacBook](MACBOOK.md).

### Ручной запуск

После нагрузочного теста запустить локальный Jaeger в отдельной вкладке. Для учебного стенда использовать локальную машину без доступа извне. Открыть http://127.0.0.1:16686.

```bash
jaeger-all-in-one --collector.otlp.enabled=true --query.http-server.host-port=127.0.0.1:16686
```

В другой вкладке выполнить команды ниже. У Java Agent включена передача контекста в ExecutorService и HTTP. Для компактной трассы отключена детализация JDBC и Hibernate.

```bash
curl -fL https://repo.maven.apache.org/maven2/io/opentelemetry/javaagent/opentelemetry-javaagent/2.26.0/opentelemetry-javaagent-2.26.0.jar -o target/otel.jar
export OTEL_METRICS_EXPORTER=none OTEL_LOGS_EXPORTER=none OTEL_TRACES_EXPORTER=otlp
export OTEL_TRACES_SAMPLER=always_on OTEL_BSP_SCHEDULE_DELAY=500
export OTEL_EXPORTER_OTLP_ENDPOINT=http://127.0.0.1:4318 OTEL_EXPORTER_OTLP_PROTOCOL=http/protobuf
export OTEL_INSTRUMENTATION_JDBC_ENABLED=false OTEL_INSTRUMENTATION_HIBERNATE_ENABLED=false OTEL_INSTRUMENTATION_SPRING_DATA_ENABLED=false
OTEL_SERVICE_NAME=wb-fixture java -javaagent:target/otel.jar perf/Fixture.java &
fx=$!
trap 'kill "$fx" 2>/dev/null || true' EXIT
OTEL_SERVICE_NAME=wb-parser java -XX:ActiveProcessorCount=4 -Xmx384m -javaagent:target/otel.jar -jar target/parser-0.0.1-SNAPSHOT.jar --spring.profiles.active=perf
```

После запуска приложения в ещё одной вкладке сделать два успешных запроса и один с имитацией ошибки. Найти второй traceId в логе stage=job и открыть его в Jaeger. Для ранее записанной трассы Linux использовать загрузку JSON из `perf/results/trace.json`.

```bash
for n in 207235866 207235866 999; do
  curl -sS -H 'Content-Type: application/json' -d "{\"productUrl\":\"https://www.wildberries.ru/catalog/$n/detail.aspx\"}" http://127.0.0.1:8080/api/parsing/wildberries
  sleep 2
done
curl -sS http://127.0.0.1:8081/actuator/prometheus | grep '^parser_jobs\|^parser_reviews'
```

Для выгрузки чисел из снимка в VisualVM 2.2 можно использовать утилиту из каталога perf. В переменной VISUALVM_HOME указать каталог с подкаталогом visualvm/modules.

```bash
java -Xmx1g -cp "$VISUALVM_HOME/visualvm/modules/org-graalvm-visualvm-lib-jfluid-heap.jar" perf/HeapReport.java target/parser.hprof >target/heap.csv
```
