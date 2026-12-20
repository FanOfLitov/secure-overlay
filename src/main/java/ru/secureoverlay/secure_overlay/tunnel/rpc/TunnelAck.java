package ru.secureoverlay.secure_overlay.tunnel.rpc;
import java.util.UUID;
public record TunnelAck(UUID tunnelId, boolean delivered, String reason, UUID messageId, String authenticationTag) {
    public TunnelAck(UUID tunnelId, boolean delivered, String reason) {
        this(tunnelId, delivered, reason, null, null);
    }
}
