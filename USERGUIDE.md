# Руководство пользователя

## Подготовка

1. Установить JDK 21, Python 3, Matplotlib, tcpdump для новой записи трафика.
2. Клонировать репозиторий, перейти в корень. Проверить `java -version` и `./gradlew --version`.
3. Выполнить `./gradlew clean test` и `bash scripts/review-acceptance.sh`.

## Запуск отдельного узла

```bash
./gradlew bootRun --args='--overlay.mode=server --overlay.port=9001 --overlay.state-directory=data/node-9001'
```

После появления `[NODE] listening identity=...` узел готов. Во втором терминале использовать полный NodeID первого узла:

```bash
./gradlew bootRun --args='--overlay.mode=client --overlay.port=9002 --overlay.peer-port=9001 --overlay.host=127.0.0.1 --overlay.peer-node-id=NODE_ID --overlay.state-directory=data/node-9002'
```

Ожидаемый результат — authenticated PING/PONG. Для запуска второго сервера заменить `client` на `server`; при наличии seed параметров выполняется bootstrap. Завершение сервера — Ctrl+C. Не копировать `data/` или приватные ключи в Git.

## Воспроизводимая демонстрация

```bash
bash scripts/review-acceptance.sh
./gradlew runExperiment
./gradlew runTunnelExperiment
./gradlew runPropertyExperiments
./gradlew runConvergenceExperiment
bash scripts/capture-tls.sh
```

Сетевые тесты используют настоящий TLS runtime. `runPropertyExperiments` читает две конфигурации и формирует сравнение двух/трёх relay, а также пять отказов держателя записи. `runExperiment` измеряет DHT lookup и экспортирует buckets; `runConvergenceExperiment` отдельно измеряет холодные старты. Неудачные наблюдения остаются в данных.

## Полный запуск

```bash
bash scripts/final-acceptance.sh
```

Запрос sudo нужен только для tcpdump. Скрипт проверяет результаты тестов, свежий pcap, число наблюдений и свойства CSV/JSON; лишь затем строит графики и manifest. При ошибке смотрите `experiments/review-*.log`, `build/reports/tests/test/index.html` и CSV. Не заменяйте отсутствующие результаты старыми файлами.

Опциональный dashboard: `cd frontend && npm install && npm run dev` после синхронизации данных скриптом `scripts/sync-dashboard-data.sh`. Источником для выводов остаются сырые CSV/JSON.
