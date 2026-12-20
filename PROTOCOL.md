# Сетевой протокол Secure Overlay

## Защищённое соединение

Каждый production RPC открывает TLS 1.3-соединение с взаимной аутентификацией. Публичный ключ сертификата используется для вычисления NodeID = SHA-256(X.509 SubjectPublicKeyInfo Ed25519). Клиенту заранее требуется `Contact` с ожидаемым NodeID. Вызов только по host/port отклоняется до соединения. После TLS handshake клиент передаёт 64 байта защищённого preface: 32 байта собственного NodeID и 32 байта ожидаемого NodeID сервера. Сервер сверяет обе части с identity TLS и собственной таблицей. Только после проверки preface выполняется обработка кадра.

Самоподписанный сертификат удостоверяет владение ключом, но не принадлежность реальному человеку или внешней организации. Начальный seed NodeID задаётся доверенным способом вне протокола.

## Кадр

Бинарный заголовок 24 байта: version (1), frame type (1), flags (2), request UUID (16), длина payload (4). Максимальная длина payload — 65536 байт. JSON используется для payload; сетевой frame type и request UUID проверяются при получении ответа. Защита внешнего request UUID существует на уровне узла.

| Код | Тип | Код | Тип |
|---:|---|---:|---|
|1|PING|2|PONG|
|3|FIND_NODE_REQUEST|4|FIND_NODE_RESPONSE|
|5|STORE_REQUEST|6|STORE_RESPONSE|
|7|FIND_VALUE_REQUEST|8|FIND_VALUE_RESPONSE|
|9|TUNNEL_BUILD|10|TUNNEL_BUILD_OK|
|11|TUNNEL_BUILD_FAIL|12|TUNNEL_DATA|
|13|TUNNEL_ACK|14|TUNNEL_CLOSE|
|15|APP_MESSAGE (зарезервировано)|16|APP_ACK (зарезервировано)|
|17|ERROR|||

Текущая версия payload несовместима с ранее снятыми plaintext/TLS-дампами, поскольку изменились preface и tunnel handshake. Все узлы стенда используют одну версию кода.

## DHT

`FIND_NODE_REQUEST`: `targetNodeId`, `listenPort`. Слушающий порт — подсказка адреса, identity берётся из TLS, а не из непроверенного поля JSON. Ответ содержит список `ContactDto(nodeId, host, port)`; каждый последующий RPC закреплён за ожидаемым NodeID. Контакт цели не считается подтверждённым до прямого pinned PING. `FIND_VALUE` проверяет подпись и derived key возвращённой записи.

`NodeRecord` содержит `nodeId`, `identityPublicKey`, `addresses`, `sequenceNumber`, `issuedAtEpochMs`, `expiresAtEpochMs`, `signature`. Подпись Ed25519 вычисляется над детерминированным length-prefixed представлением полей без signature. Ключ DHT = SHA-256(UTF-8 `node:` || raw NodeID). `STORE_REQUEST` содержит requestedKey и NodeRecord. Запись произвольного legacy DhtRecord отвергается сетевым обработчиком. `STORE_RESPONSE` возвращает флаг и причину. Репликация R=3: здоровый прогон проверяет наличие трёх копий, write quorum >=2; проверяется также чтение после отказа хранителя.

## Туннель

`TUNNEL_BUILD` содержит tunnelId, инициаторский X25519 public key, identity отправителя и подпись, destination NodeID, полный подписанный маршрут и его оставшийся суффикс. Подписываемое представление — доменно разделённая length-prefixed последовательность: tunnelId, initiatorNodeId, initiatorIdentityPublicKey, destinationNodeId, initiatorEphemeralPublicKey, полный список узлов (nodeId, host, port). Каждый hop проверяет подпись и что он расположен в подписанном маршруте; предыдущий hop сверяется с TLS peer identity. Не допускаются повторяющиеся NodeID и маршруты менее двух relay.

Получатель генерирует X25519 ephemeral key и подписывает response transcript, включающий полный request transcript, подпись инициатора и собственный ephemeral key. Клиент проверяет Ed25519 подпись и derived NodeID identity key получателя против ожидаемого destination. Подмена ключа relay не приводит к принятию туннеля. Сессионный AES key выводится из X25519 shared secret через HKDF-SHA256 с tunnelId. Relay получает ciphertext, не endpoint key.

`TUNNEL_DATA`: tunnelId, AES-GCM nonce и ciphertext; AAD — tunnelId. Plaintext начинается с 16 байт message UUID, затем прикладные данные. После успешной AEAD-проверки получатель атомарно добавляет запись в историю по `(initiatorNodeId, messageId)`. Повтор той же нагрузки возвращает аутентифицированный DUPLICATE без повторного прикладного действия; повтор с иными данными даёт CONFLICT. Новое TCP-соединение или внешний request UUID не сбрасывают историю. При перестроении туннеля recovery повторно использует тот же message UUID.

Успешный `TUNNEL_ACK` связывает tunnelId, messageId, delivered и reason через HMAC-SHA256 на отдельном производном ACK-ключе. Неаутентифицированный успешный ACK не принимается. `TUNNEL_CLOSE` разрешён только предыдущему аутентифицированному hop. История доставки и tombstone tunnelId остаются в пределах жизни узла.

## Проверки

`TlsDhtIntegrationTest`, `TunnelIdentitySubstitutionIntegrationTest`, `MultiHopTunnelIntegrationTest` выполняют реальные socket-сценарии. Вредоносный relay из теста имеет допустимую TLS identity, пересылает реальный запрос, получает корректно подписанный ответ и заменяет ephemeral public key: отправитель обязан отклонить его. Контрольный pcap создаётся заново через `scripts/capture-tls.sh`.
