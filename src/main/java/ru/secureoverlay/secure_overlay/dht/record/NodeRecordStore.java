package ru.secureoverlay.secure_overlay.dht.record;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public final class NodeRecordStore {

    private final ConcurrentMap<String, NodeRecord> records =
            new ConcurrentHashMap<>();


    public synchronized NodeRecordStoreResult put(
            String requestedKey,
            NodeRecord candidate,
            Instant now
    ) {

        NodeRecord current =
                records.get(
                        requestedKey
                );


        Long currentSequence =
                current == null
                        ? null
                        : current.sequenceNumber();


        NodeRecordValidationResult validation =
                NodeRecordValidator.validate(
                        candidate,
                        requestedKey,
                        now,
                        currentSequence
                );


        if (!validation.valid()) {

            return mapValidationFailure(
                    validation.error()
            );
        }


        if (current == null) {

            records.put(
                    requestedKey,
                    candidate
            );

            return NodeRecordStoreResult.STORED;
        }


        if (candidate.sequenceNumber()
                < current.sequenceNumber()) {

            return NodeRecordStoreResult.ROLLBACK;
        }


        if (candidate.sequenceNumber()
                == current.sequenceNumber()) {

            if (candidate.equals(
                    current
            )) {

                return NodeRecordStoreResult
                        .ALREADY_STORED;
            }

            /*
             * Одинаковая версия,
             * но различное содержимое.
             *
             * Не выбираем произвольно,
             * а отклоняем конфликт.
             */
            return NodeRecordStoreResult
                    .VERSION_CONFLICT;
        }


        records.put(
                requestedKey,
                candidate
        );

        return NodeRecordStoreResult.UPDATED;
    }


    public synchronized Optional<NodeRecord> get(
            String requestedKey,
            Instant now
    ) {

        NodeRecord record =
                records.get(
                        requestedKey
                );


        if (record == null) {

            return Optional.empty();
        }


        /*
         * Запись повторно проверяется
         * при чтении.
         *
         * Мы не считаем ранее сохранённую
         * запись автоматически доверенной.
         */
        NodeRecordValidationResult validation =
                NodeRecordValidator.validate(
                        record,
                        requestedKey,
                        now
                );


        if (!validation.valid()) {

            records.remove(
                    requestedKey,
                    record
            );

            return Optional.empty();
        }


        return Optional.of(
                record
        );
    }


    public synchronized boolean contains(
            String requestedKey,
            Instant now
    ) {

        return get(
                requestedKey,
                now
        ).isPresent();
    }


    public synchronized int size(
            Instant now
    ) {

        cleanupExpired(
                now
        );

        return records.size();
    }


    public synchronized int cleanupExpired(
            Instant now
    ) {

        int before =
                records.size();


        records.entrySet()
                .removeIf(
                        entry -> {

                            NodeRecordValidationResult result =
                                    NodeRecordValidator.validate(
                                            entry.getValue(),
                                            entry.getKey(),
                                            now
                                    );

                            return !result.valid();
                        }
                );


        return before
                - records.size();
    }


    private static NodeRecordStoreResult mapValidationFailure(
            NodeRecordError error
    ) {

        if (error
                == NodeRecordError
                .REQUESTED_KEY_MISMATCH) {

            return NodeRecordStoreResult
                    .REQUESTED_KEY_MISMATCH;
        }


        if (error
                == NodeRecordError.ROLLBACK) {

            return NodeRecordStoreResult
                    .ROLLBACK;
        }


        return NodeRecordStoreResult
                .INVALID_RECORD;
    }
}