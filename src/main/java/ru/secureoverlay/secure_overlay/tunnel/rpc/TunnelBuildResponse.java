package ru.secureoverlay.secure_overlay.tunnel.rpc;
import java.util.UUID;
public record TunnelBuildResponse(UUID tunnelId, boolean built, String destinationEphemeralPublicKey,
        String reason, String destinationIdentityPublicKey, String destinationSignature) {
    public TunnelBuildResponse(UUID tunnelId, boolean built, String ephemeral, String reason) {
        this(tunnelId, built, ephemeral, reason, null, null);
    }
}
