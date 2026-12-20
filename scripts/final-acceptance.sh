#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p experiments
# This script intentionally fails if a measured property is not satisfied.
./gradlew clean test 2>&1 | tee experiments/review-regression.log
python3 scripts/check-network-tests.py
# Capture only new real TLS traffic, after checking the relevant test suite.
bash scripts/capture-tls.sh
./gradlew runExperiment 2>&1 | tee experiments/review-dht.log
./gradlew runConvergenceExperiment 2>&1 | tee experiments/review-convergence.log
./gradlew runTunnelExperiment 2>&1 | tee experiments/review-tunnel.log
./gradlew runPropertyExperiments 2>&1 | tee experiments/review-properties.log
./gradlew runSerializationBenchmark
python3 scripts/check-experiment-properties.py
PYTHON=python3
[[ ! -x .venv/bin/python ]] || PYTHON=.venv/bin/python
"$PYTHON" scripts/plot_experiments.py
python3 - <<'PYTHON'
import json,subprocess,datetime,pathlib,hashlib
r=pathlib.Path('experiments')
files=['lookup-results.csv','routing-buckets.csv','routing-buckets.json','convergence-results.csv','tunnel-results.csv','holder-failure-results.csv','relay-comparison.csv','serialization-benchmark.csv','tls-check.pcap']
manifest={'generated_at_utc':datetime.datetime.now(datetime.timezone.utc).isoformat(),'git_commit':subprocess.check_output(['git','rev-parse','HEAD'],text=True).strip(),'source_dirty':bool(subprocess.check_output(['git','status','--porcelain','--','src','build.gradle.kts','config','scripts'],text=True).strip()),'java':subprocess.check_output(['java','-version'],stderr=subprocess.STDOUT,text=True).splitlines()[0],'node_count':12,'k':3,'alpha':3,'R':3,'result_limit':3,'socket_timeout_ms':5000,'record_ttl_ms':300000,'replay_ttl_ms':300000,'lookup_seeds':[12345,54321],'convergence_seeds':list(range(910001,910006)),'time_base':'System.nanoTime, integer ms','topologies':['RING','STAR'],'sha256':{f:hashlib.sha256((r/f).read_bytes()).hexdigest() for f in files}}
(r/'run-manifest.json').write_text(json.dumps(manifest,indent=2)+'\n')
PYTHON
printf '\nFINAL ACCEPTANCE SUCCESSFUL\n'
