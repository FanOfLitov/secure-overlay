package ru.secureoverlay.secure_overlay.dht.record;

public enum NodeRecordStoreResult {

    STORED,
    UPDATED,
    ALREADY_STORED,

    INVALID_RECORD,
    REQUESTED_KEY_MISMATCH,
    ROLLBACK,
    VERSION_CONFLICT
}