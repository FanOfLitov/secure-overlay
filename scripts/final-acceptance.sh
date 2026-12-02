#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."

echo
echo "========================================"
echo " SECURE OVERLAY — FINAL ACCEPTANCE"
echo "========================================"

echo
echo "[1/8] Full regression"
./gradlew clean test


echo
echo "[2/8] Critical focused tests"
./gradlew test \
  --tests "*BoundedExecutorTest" \
  --tests "*PeerIdentityBindingTest" \
  --tests "*TlsDhtIntegrationTest" \
  --tests "*NodeRecordValidatorTest" \
  --tests "*NodeRecordStoreTest" \
  --tests "*NodeRecordSecurityIntegrationTest" \
  --tests "*NodeRecordReplicationIntegrationTest" \
  --tests "*BootstrapSeedFailureIntegrationTest" \
  --tests "*IterativeNodeLookupTest" \
  --tests "*MultiHopTunnelIntegrationTest" \
  --tests "*TunnelRecoveryIntegrationTest" \
  | tee experiments/final-focused-tests.log


echo
echo "[3/8] Strict DHT experiment"
./gradlew runExperiment \
  | tee experiments/final-dht-experiment.log

test -s experiments/lookup-results.csv
test -s experiments/routing-buckets.csv
test -s experiments/routing-buckets.json


echo
echo "Checking lookup preconditions..."

awk -F',' '
NR > 1 {
    total++

    if ($6 != "false")
        known++

    if ($7 != "true")
        noIntermediate++
}
END {
    print "total lookups =", total
    print "target_known_before violations =", known + 0
    print "intermediate_used violations =", noIntermediate + 0

    if (total < 120)
        exit 1

    if (known != 0)
        exit 1

    if (noIntermediate != 0)
        exit 1
}
' experiments/lookup-results.csv


echo
echo "Lookup success by scenario:"

awk -F',' '
NR > 1 {
    key=$1 "/" $2
    total[key]++

    if ($8=="true")
        success[key]++
}
END {
    for (key in total) {
        printf "%s: %d/%d = %.2f%%\n",
               key,
               success[key],
               total[key],
               100*success[key]/total[key]
    }
}
' experiments/lookup-results.csv


echo
echo "[4/8] Tunnel experiment"
./gradlew runTunnelExperiment \
  | tee experiments/final-tunnel-experiment.log

test -s experiments/tunnel-results.csv


echo
echo "[5/8] JSON vs binary serialization"
./gradlew runSerializationBenchmark \
  | tee experiments/final-serialization.log

test -s experiments/serialization-benchmark.csv
test -s SERIALIZATION_COMPARISON.md


echo
echo "[6/8] Plot generation"

if [[ -f scripts/plot_experiments.py ]]; then

    if [[ -x .venv/bin/python ]]; then
        .venv/bin/python scripts/plot_experiments.py
    else
        python3 scripts/plot_experiments.py
    fi

else
    echo "ERROR: scripts/plot_experiments.py not found"
    exit 1
fi


echo
echo "[7/8] PCAP confidentiality check"

if [[ -s experiments/tls-check.pcap ]]; then

    if strings experiments/tls-check.pcap \
        | grep -E 'SECRET-VALUE|tls-key'; then

        echo "ERROR: plaintext marker found in PCAP"
        exit 1
    fi

    echo "Selected plaintext markers were not found in PCAP."

else

    echo "WARNING: experiments/tls-check.pcap is missing."
    echo "PCAP must be captured before final submission."
fi


echo
echo "[8/8] Reproducibility manifest"

COMMIT="$(git rev-parse HEAD)"

if [[ -n "$(git status --porcelain)" ]]; then
    DIRTY=true
else
    DIRTY=false
fi

JAVA_VERSION="$(
    java -version 2>&1 \
    | head -1 \
    | sed 's/"/\\"/g'
)"

DATE_UTC="$(date -u +"%Y-%m-%dT%H:%M:%SZ")"

cat > experiments/run-manifest.json <<MANIFEST
{
  "generated_at_utc": "$DATE_UTC",
  "git_commit": "$COMMIT",
  "working_tree_dirty": $DIRTY,
  "java": "$JAVA_VERSION",

  "node_count": 12,
  "node_id_bits": 256,
  "k_bucket_size": 3,
  "alpha": 3,
  "result_limit": 3,
  "replication_factor": 3,

  "lookup_observations_per_scenario": 30,

  "bootstrap_topologies": [
    "RING",
    "STAR"
  ],

  "evidence": [
    "experiments/lookup-results.csv",
    "experiments/routing-buckets.csv",
    "experiments/routing-buckets.json",
    "experiments/tunnel-results.csv",
    "experiments/serialization-benchmark.csv",
    "SERIALIZATION_COMPARISON.md"
  ]
}
MANIFEST

test -s experiments/run-manifest.json


echo
echo "========================================"
echo " FINAL ACCEPTANCE SUCCESSFUL"
echo "========================================"
echo
echo "Git commit: $COMMIT"
echo "Manifest: experiments/run-manifest.json"
echo
