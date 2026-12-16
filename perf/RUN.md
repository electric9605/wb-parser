# Как повторить эксперимент

Команды выполняются из корня проекта в разных вкладках Terminal. Нужны JDK 21, Apache JMeter 5.6.3 в PATH, Python 3.11+ и curl. Для первой сборки Maven скачивает зависимости. Для графиков нужны Prometheus 2.55.1 и Grafana 11.5.2, для трассировки Jaeger 1.65.0 и Java Agent 2.26.0. В эксперименте использованы локальные бинарные сборки. На macOS подойдут сборки для своей архитектуры.

## Нагрузка и метрики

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
bash perf/run.sh
```

Скрипт собирает проект, запускает локальный источник и две JVM по очереди. Результаты сохраняются в perf/runs с отметкой времени. Файлы в perf/results содержат исходный эксперимент. В http://127.0.0.1:3000/d/wb-perf/wb выбрать последние пять минут. В Grafana расчёт rate использует окно 5 с, поэтому короткие пики сглажены. Гистограмма времени парсинга доступна по запросу

```promql
histogram_quantile(0.95, sum by (variant, le) (rate(parser_duration_seconds_bucket[5s])))
```

JMeter использует реальные маршруты приложения на 8080. Запускать план только с профилем perf, иначе приложение отправит запросы к Wildberries. Для пересчёта итогов сохранённого эксперимента выполнить `python3 perf/analyze.py`. Для интерактивного отчёта выполнить `jmeter -g perf/results/after/load.jtl -o target/jmeter-after` и открыть index.html из новой папки.

## JMH

```bash
./mvnw test-compile dependency:build-classpath -Dmdep.outputFile=target/classpath.txt
java -Xmx384m -XX:ActiveProcessorCount=4 \
  -cp "target/classes:target/test-classes:$(cat target/classpath.txt)" \
  org.openjdk.jmh.Main MappingBenchmark -prof gc -rf csv -rff target/jmh.csv
```

## VisualVM и дампы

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

После запуска приложения в ещё одной вкладке сделать два успешных запроса и один с имитацией ошибки. Найти второй traceId в логе stage=job и открыть его в Jaeger. Для ранее записанной трассы использовать загрузку JSON из perf/results/trace.json.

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
