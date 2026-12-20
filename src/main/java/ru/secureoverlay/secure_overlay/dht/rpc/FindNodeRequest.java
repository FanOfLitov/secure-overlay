package ru.secureoverlay.secure_overlay.dht.rpc;
public record FindNodeRequest(String targetNodeId, int listenPort) {
    public FindNodeRequest(String targetNodeId) { this(targetNodeId,0); }
}
