#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p experiments
./gradlew test --rerun-tasks --tests '*OverlayNodeConfigurationIntegrationTest' --tests '*NetworkLookupCandidateFailureIntegrationTest' --tests '*TcpServerTest' --tests '*TlsDhtIntegrationTest' \
 --tests '*DhtStorageIntegrationTest' --tests '*ReplicationFailureIntegrationTest' \
 --tests '*FiveNodeBootstrapIntegrationTest' --tests '*FindNodeIntegrationTest' \
 --tests '*MultiHopTunnelIntegrationTest' --tests '*TunnelIdentitySubstitutionIntegrationTest' \
 --tests '*TunnelRecoveryIntegrationTest' 2>&1 | tee experiments/review-network-tests.log
python3 scripts/check-network-tests.py
printf '\nSECURE NETWORK PROPERTY TESTS PASSED\n'
