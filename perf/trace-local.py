"""Проверка двух JVM с OpenTelemetry Java Agent и локальным Jaeger 1.65."""
import json
import os
import re
import socket
import subprocess
import sys
import tempfile
import time
from contextlib import ExitStack
from pathlib import Path
from urllib.error import URLError
from urllib.request import Request, urlopen

root = Path(__file__).resolve().parents[1]
agent = Path(sys.argv[1]).resolve()
jar = root / 'target/parser-0.0.1-SNAPSHOT.jar'
jaeger = 'http://127.0.0.1:16686/api'
api = 'http://127.0.0.1:18080/api/parsing'
actuator = 'http://127.0.0.1:18081/actuator'


def fetch(url, body=None):
    req = Request(url, data=json.dumps(body).encode() if body else None,
                  headers={'Content-Type': 'application/json'})
    with urlopen(req, timeout=5) as response:
        return response.read()


def wait_for(fn, timeout=30):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        try:
            result = fn()
            if result:
                return result
        except URLError:
            pass
        time.sleep(0.25)
    raise TimeoutError(f'Нет результата за {timeout} с. См. логи в {out}')


def stop(proc):
    if proc.poll() is None:
        proc.terminate()
        proc.wait(timeout=30)


def launch(name, *args):
    env = dict(os.environ, OTEL_SERVICE_NAME=name, OTEL_METRICS_EXPORTER='none',
               OTEL_LOGS_EXPORTER='none', OTEL_TRACES_EXPORTER='otlp',
               OTEL_TRACES_SAMPLER='always_on', OTEL_BSP_SCHEDULE_DELAY='500',
               OTEL_EXPORTER_OTLP_TRACES_ENDPOINT='http://127.0.0.1:4318/v1/traces',
               OTEL_EXPORTER_OTLP_TRACES_PROTOCOL='http/protobuf',
               OTEL_INSTRUMENTATION_JDBC_ENABLED='false',
               OTEL_INSTRUMENTATION_HIBERNATE_ENABLED='false',
               OTEL_INSTRUMENTATION_SPRING_DATA_ENABLED='false')
    with (out / f'{name}.log').open('w') as log:
        proc = subprocess.Popen(['java', '-XX:ActiveProcessorCount=4', '-Xmx384m',
                                 f'-javaagent:{agent}', *args], env=env, cwd=root,
                                stdout=log, stderr=subprocess.STDOUT)
    stack.callback(stop, proc)
    return proc


def completed(job_id):
    job = json.loads(fetch(f'{api}/{job_id}'))
    return job if job['status'] not in ('PENDING', 'RUNNING') else None


def trace_for(trace_id):
    result = json.loads(fetch(f'{jaeger}/traces/{trace_id}'))
    if not result.get('data'):
        return None
    trace = result['data'][0]
    spans = {s['operationName']: s for s in trace['spans']}
    path = ['POST /api/parsing/wildberries', 'parser.job', 'parser.fetch', 'GET', 'GET /']
    if not all(name in spans for name in path):
        return None
    for parent, child in zip(path, path[1:]):
        assert any(ref['spanID'] == spans[parent]['spanID'] and ref['refType'] == 'CHILD_OF'
                   for ref in spans[child]['references'])
    services = [trace['processes'][spans[name]['processID']]['serviceName'] for name in path]
    assert services == ['wb-parser'] * 4 + ['wb-fixture']
    tags = {name: {tag['key']: tag['value'] for tag in span['tags']} for name, span in spans.items()}
    failed = tags['parser.job']['parser.outcome'] == 'FAILED'
    assert tags['GET /']['http.response.status_code'] == (503 if failed else 200)
    if failed:
        assert tags['parser.job']['otel.status_code'] == 'ERROR'
    if failed or {'parser.map', 'parser.persist', 'parser.finish'} <= spans.keys():
        return result


def job_traces():
    log = (out / 'wb-parser.log').read_text()
    matches = re.findall(r'stage=job .*?traceId=([a-f0-9]{32})', log)
    return matches if len(matches) >= 3 else None


if not agent.is_file() or not jar.is_file():
    sys.exit('Нужны JAR приложения и путь к OpenTelemetry Java Agent')
fetch(jaeger + '/services')
for port in (8099, 18080, 18081):
    with socket.socket() as sock:
        if sock.connect_ex(('127.0.0.1', port)) == 0:
            sys.exit(f'Порт {port} занят')
(root / 'perf/runs').mkdir(exist_ok=True)
out = Path(tempfile.mkdtemp(prefix='traces-', dir=root / 'perf/runs'))
print(out, flush=True)
with ExitStack() as stack:
    fixture = launch('wb-fixture', 'perf/Fixture.java')
    app = launch('wb-parser', '-jar', str(jar), '--spring.profiles.active=perf',
                 '--parser.fixture=http://127.0.0.1:8099', '--server.port=18080',
                 '--management.server.port=18081', '--parser.baseline=false')
    wait_for(lambda: fetch('http://127.0.0.1:8099/1'), 60)
    wait_for(lambda: json.loads(fetch(actuator + '/health'))['status'] == 'UP', 60)
    for i, product in enumerate(['207235866', '207235866', '999'], 1):
        if app.poll() is not None or fixture.poll() is not None:
            sys.exit('Тестовая JVM остановлена')
        body = {'productUrl': f'https://www.wildberries.ru/catalog/{product}/detail.aspx'}
        job_id = json.loads(fetch(api + '/wildberries', body))['id']
        job = wait_for(lambda: completed(job_id))
        (out / f'job{i}.json').write_text(json.dumps(job, ensure_ascii=False))
        assert job['status'] == ('FAILED' if product == '999' else 'COMPLETED'), job['status']
        if product != '999':
            assert job['reviewsCount'] == 100
    metrics = fetch(actuator + '/prometheus').decode()
    (out / 'trace.prom').write_text(metrics)
    assert re.search(r'^parser_reviews_inserted_total 100(?:\.0)?$', metrics, re.M)
    ids = wait_for(job_traces)
    assert len(set(ids)) == 3
    for i, trace_id in enumerate(ids, 1):
        result = wait_for(lambda: trace_for(trace_id))
        (out / f'trace{i}.json').write_text(json.dumps(result))
        spans = result['data'][0]['spans']
        print(i, trace_id, len(spans), 'spans')
