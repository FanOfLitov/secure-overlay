#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p experiments
command -v tcpdump >/dev/null || { echo 'Install tcpdump first'; exit 1; }
sudo -v
# Do not reuse the previous capture. tcpdump writes to stdout into a user-owned file.
tmp=$(mktemp experiments/.tls-capture.XXXXXX)
pidfile=$(mktemp experiments/.tls-pid.XXXXXX)
launcher=""
cleanup() {
  if [[ -s "$pidfile" ]]; then sudo -n kill -INT "$(cat "$pidfile")" 2>/dev/null || true; fi
  if [[ -n "$launcher" ]]; then wait "$launcher" 2>/dev/null || true; fi
  rm -f "$pidfile" "$tmp"
}
trap cleanup EXIT
sudo -n bash -c 'echo $$ > "$1" && exec tcpdump -i lo -s 0 -U -w - "tcp port 9901"' _ "$pidfile" > "$tmp" 2> experiments/review-pcap.log &
launcher=$!
for _ in $(seq 1 50); do
  if grep -q 'listening on' experiments/review-pcap.log; then break; fi
  kill -0 "$launcher" 2>/dev/null || { cat experiments/review-pcap.log; exit 1; }
  sleep 0.1
done
grep -q 'listening on' experiments/review-pcap.log
./gradlew test --rerun-tasks --tests '*TlsDhtIntegrationTest.shouldStoreAndFindValueOverMutualTls'
sudo -n kill -INT "$(cat "$pidfile")"
wait "$launcher" || true
launcher=""
rm -f "$pidfile"
packets=$(tcpdump -nr "$tmp" 2>/dev/null | wc -l)
[[ "$packets" -ge 10 ]] || { echo "Capture has insufficient packets: $packets"; exit 1; }
if LC_ALL=C grep -aFq 'overlay-pcap-marker.invalid' "$tmp"; then echo 'Plaintext marker found'; exit 1; fi
mv "$tmp" experiments/tls-check.pcap
printf '[PASS] new protected-socket PCAP: %s packets; marker absent\n' "$packets"
