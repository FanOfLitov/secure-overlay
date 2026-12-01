# JSON vs length-prefixed binary serialization

The benchmark compares the same logical protocol messages encoded as JSON and as a compact length-prefixed binary format.

Production Secure Overlay traffic remains JSON; the binary codec is used only for reproducible comparison.

## Measured results

| Message | Format | Size, bytes | Encode avg, us | Decode avg, us |
|---|---:|---:|---:|---:|
| FIND_VALUE_REQUEST | JSON | 74 | 57.148 | 52.856 |
| FIND_VALUE_REQUEST | BINARY | 68 | 15.088 | 7.427 |
| NODE_RECORD | JSON | 416 | 51.279 | 63.317 |
| NODE_RECORD | BINARY | 308 | 7.943 | 17.141 |

## Qualitative comparison

| Criterion | JSON | Length-prefixed binary |
|---|---|---|
| Human readability | High; payload can be inspected directly | Low; binary decoder is required |
| Validation | Field names make structural errors easier to diagnose | Explicit length, count and bounds checks are required |
| Extensibility | New optional fields can be added relatively easily | Schema/order changes require versioning or tagged fields |
| Payload overhead | Higher because field names and textual numbers are transmitted | Lower because fields are encoded directly |
| Debugging | Convenient with logs and common tools | Less convenient without dedicated tooling |

## Reproduction

```bash
./gradlew runSerializationBenchmark
cat experiments/serialization-benchmark.csv
cat SERIALIZATION_COMPARISON.md
```

The timing numbers are a lightweight engineering benchmark, not a JMH microbenchmark. They are intended for repeatable comparison in the coursework environment.
