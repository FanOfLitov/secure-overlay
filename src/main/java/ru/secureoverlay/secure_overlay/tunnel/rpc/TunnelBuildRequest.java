package ru.secureoverlay.secure_overlay.tunnel.rpc;
import ru.secureoverlay.secure_overlay.dht.rpc.ContactDto;
import java.util.List;
import java.util.UUID;

public record TunnelBuildRequest(UUID tunnelId, String initiatorEphemeralPublicKey,
        List<ContactDto> remainingRoute, String initiatorNodeId, String initiatorIdentityPublicKey,
        String destinationNodeId, List<ContactDto> fullRoute, String initiatorSignature) {
    public TunnelBuildRequest forward(List<ContactDto> remaining) {
        return new TunnelBuildRequest(tunnelId, initiatorEphemeralPublicKey, List.copyOf(remaining),
                initiatorNodeId, initiatorIdentityPublicKey, destinationNodeId, fullRoute, initiatorSignature);
    }
}
