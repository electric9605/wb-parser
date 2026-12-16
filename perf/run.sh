#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
for tool in java jmeter python3 curl; do command -v "$tool" >/dev/null; done
for port in 8080 8081 8099; do
 if curl -s --max-time 1 -o /dev/null "http://127.0.0.1:$port/"; then echo "Порт $port занят"; exit 1; fi
done
./mvnw package
root="$PWD/perf/runs/$(date +%Y%m%d-%H%M%S)"
mkdir -p "$root"
trap 'for pid in ${app:-} ${fx:-}; do kill "$pid" 2>/dev/null || true; done' EXIT
java perf/Fixture.java >"$root/fixture.log" 2>&1 & fx=$!
act=http://127.0.0.1:8081/actuator
for mode in before after; do
 d="$root/$mode"; mkdir "$d"
 baseline=false; if [[ $mode == before ]]; then baseline=true; fi
 java -XX:ActiveProcessorCount=4 -Xms256m -Xmx384m -XX:+UseG1GC \
   "-Xlog:gc:file=$d/gc.log:time,uptime" "-XX:StartFlightRecording=filename=$d/profile.jfr,settings=profile,dumponexit=true" \
   -jar target/parser-0.0.1-SNAPSHOT.jar --spring.profiles.active=perf --parser.baseline="$baseline" \
   --management.metrics.tags.variant="$mode" >"$d/app.log" 2>&1 & app=$!
 for i in {1..60}; do curl -fs "$act/health" >"$d/health.json" && break; sleep 1; done
 kill -0 "$app"; kill -0 "$fx"
 curl -fs "$act/prometheus" | grep "parser_sql_prepared.*variant=\"$mode\"" >/dev/null
 for key in metrics info; do curl -fs "$act/$key" >"$d/$key.json"; done
 jmeter -n -t perf/load.jmx -Jloops=8 -l "$d/warmup.jtl" -j "$d/warmup.log" >"$d/warmup.txt"
 curl -fs "$act/prometheus"|grep '^parser_sql' >"$d/sql1.txt"
 curl -fs http://127.0.0.1:8080/api/parsing/1/reviews >/dev/null
 curl -fs "$act/prometheus"|grep '^parser_sql' >"$d/sql2.txt"
 curl -fs "$act/prometheus" >"$d/start.prom"
 jmeter -n -t perf/load.jmx -Jloops=80 -l "$d/load.jtl" -j "$d/load.log" >"$d/jmeter.txt" & jp=$!
 sleep 5
 curl -fs "$act/threaddump" >"$d/threads.json"
 wait "$jp"
 curl -fs "$act/prometheus" >"$d/end.prom"
 curl -fs "$act/metrics/http.server.requests" >"$d/http.json"
 grep 'stage=' "$d/app.log" >"$d/stages.log"
 kill "$app"; wait "$app" || true; unset app
 jmeter -g "$d/load.jtl" -o "$d/html" -j "$d/report.log"
 cp "$d/html/statistics.json" "$d/"
done
python3 perf/analyze.py "$root" | tee "$root/summary.txt"
echo "$root"
