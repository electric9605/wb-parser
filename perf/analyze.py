import csv, json, statistics, re, sys, collections
from pathlib import Path
from datetime import datetime
root = Path(sys.argv[1]) if len(sys.argv)>1 else Path(__file__).parent/'results'
with (root/'jmeter.csv').open('w',encoding='utf-8-sig') as file:
 out=csv.writer(file, lineterminator="\n")
 out.writerow(['Режим','Запрос','Количество','Ошибки','Среднее, мс','Медиана, мс','p90, мс','p95, мс','p99, мс','Макс, мс','Запросов/с'])
 for mode in ['before','after']:
    p=root/mode
    def read(name):return (p/name).read_text()
    stats=json.loads(read('statistics.json'))
    for label,row in stats.items():
        out.writerow([mode,label]+[round(row[k],3) for k in ('sampleCount','errorCount','meanResTime','medianResTime','pct1ResTime','pct2ResTime','pct3ResTime','maxResTime','throughput')])
    rows=list(csv.DictReader(read('load.jtl').splitlines()))
    assert all(r['success']=='true' for r in rows)
    t0=min(int(r['timeStamp']) for r in rows)
    t1=max(int(r['timeStamp'])+int(r['elapsed']) for r in rows)
    n=stats['GET reviews']['sampleCount']
    assert n==stats['POST job']['sampleCount']
    def delta(key):
        def total(name):return sum(float(l.split()[-1]) for l in read(name+'.prom').splitlines() if l.startswith(key))
        return total('end')-total('start')
    assert delta('parser_jobs_total')==n
    print(mode, 'seconds', (t1-t0)/1000,'jobs/s',n*1000/(t1-t0),'mean ms',1000*delta('parser_duration_seconds_sum')/n)
    for k in ['parser_reviews_inserted_total','parser_sql_prepared','jvm_gc_memory_allocated_bytes_total','process_cpu_time_ns_total','jvm_gc_pause_seconds_count','jvm_gc_pause_seconds_sum']:
        print(k,delta(k))
    for stage in ['fetch','map','persist','job']:
        vals=[float(v) for v in re.findall('stage='+stage+r' ms=([\d.]+)',read('stages.log'))][-n:]
        print(stage,len(vals),statistics.mean(vals),sorted(vals)[int(.95*n)-1])
    pauses=[]
    for line in read('gc.log').splitlines():
        if ' Pause ' in line and t0<=datetime.fromisoformat(line[1:line.index(']')]).timestamp()*1000<=t1:
            pauses.append(float(line.split()[-1][:-2]))
    print('pauses, ms, Hz',len(pauses),sum(pauses),len(pauses)*1000/(t1-t0))
    threads=json.loads(read('threads.json'))['threads']
    print(collections.Counter(t['threadState'] for t in threads))
    for t in threads:
        if t['threadName'].startswith('review-parser'):
            print(t['threadName'],t['threadState'],t['stackTrace'][0]['methodName'])
