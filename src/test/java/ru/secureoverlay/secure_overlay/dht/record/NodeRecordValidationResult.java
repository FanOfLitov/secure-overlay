package ru.secureoverlay.secure_overlay.dht.record;

public record NodeRecordValidationResult(boolean valid, NodeRecordError error, String message) {

    public static NodeRecordValidationResult ok() {

        return new NodeRecordValidationResult(
                true,
                NodeRecordError.NONE,
                "VALID"
        );
    }


    public static NodeRecordValidationResult fail(NodeRecordError error, String message) {

        return new NodeRecordValidationResult(
                false,
                error,
                message
        );
    }
}