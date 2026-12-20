#!/usr/bin/env python3
import csv, collections, pathlib, json, statistics, math
root=pathlib.Path('experiments')
def read(name):
    with (root/name).open(encoding='utf-8') as f: return list(csv.DictReader(f))
def yes(v): return v=='true'
lookup=read('lookup-results.csv')
groups=collections.defaultdict(list)
for row in lookup:
    groups[(row['topology'],row['scenario'])].append(row)
    assert row['target_known_before']=='false',row
    assert row['intermediate_used']=='true' and row['intermediate_node_ids'],row
    assert all(len(i)==64 and i!=row['target_node_id'] and i!=row['source_node_id'] for i in row['intermediate_node_ids'].split(';')),row
    assert not yes(row['success']) or yes(row['target_identity_verified']),row
for topology in ['RING','STAR']:
    for scenario in ['normal','one-node-failed']:
        group=groups[(topology,scenario)]; assert len(group)>=30,(topology,scenario,len(group))
        print('[MEASURED]',topology,scenario,sum(yes(r['success']) for r in group),'/',len(group))
buckets=read('routing-buckets.csv')
with (root/'routing-buckets.json').open() as f: json_buckets=json.load(f)
assert len(json_buckets)==len(buckets)
for topology in ['RING','STAR']:
    nodes=collections.defaultdict(set); indices=collections.defaultdict(set)
    for row in buckets:
        if row['topology']!=topology:continue
        node=row['node_id'];indices[node].add(int(row['bucket_index']));nodes[node]
        assert 0<=int(row['bucket_size'])<=3,row
        if row['contact_node_id']:nodes[node].add(row['contact_node_id'])
    assert len(nodes)==12 and all(len(v)==256 for v in indices.values()),topology
    assert sum(len(v)<11 for v in nodes.values())>=math.ceil(.8*len(nodes)),topology
    print('[PASS] non-degenerate',topology)
convergence=read('convergence-results.csv')
for topology in ['RING','STAR']:
    runs=collections.defaultdict(list)
    for r in convergence:
        if r['topology']==topology:runs[int(r['run'])].append(r)
    assert len(runs)>=5,topology
    for run,rows in runs.items():
        rows.sort(key=lambda r:int(r['round']));assert len(rows)>=2
        a,b=rows[-2:];assert yes(b['converged']) and float(a['success_rate'])>=.95 and float(b['success_rate'])>=.95
        assert abs(int(b['total_contacts'])-int(a['total_contacts']))/max(1,int(a['total_contacts']))<=.1
    print('[PASS] five measured convergence runs',topology)
rows=read('tunnel-results.csv')
assert sum(r['scenario']=='normal' and yes(r['delivered']) for r in rows)>=30
assert sum(r['scenario']=='relay-failure' and yes(r['delivered']) for r in rows)>=5
assert all(yes(r['delivered']) for r in rows)
print('[PASS] tunnel delivery and recovery')
rows=read('holder-failure-results.csv');assert len(rows)>=5
assert all(int(r['attempted'])==3 and int(r['confirmations'])==3 and yes(r['read_success']) and len(r['failed_node_id'])==64 for r in rows)
print('[PASS] five actual replica-holder failures')
rows=read('relay-comparison.csv')
for relays in [2,3]:
    group=[r for r in rows if int(r['relays'])==relays];assert len(group)>=30
    assert all(yes(r['delivered']) and int(r['history_size'])==int(r['run']) for r in group)
    assert len({r['tunnel_id'] for r in group})==1
    values=[int(r['latency_ms']) for r in group]
    print('[PASS] relay-count extension',relays,'n=',len(values),'mean=',statistics.mean(values),'median=',statistics.median(values),'min=',min(values),'max=',max(values))
