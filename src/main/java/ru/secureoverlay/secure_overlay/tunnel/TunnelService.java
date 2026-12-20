package ru.secureoverlay.secure_overlay.tunnel;
import ru.secureoverlay.secure_overlay.dht.Contact;
import ru.secureoverlay.secure_overlay.dht.rpc.ContactMapper;
import ru.secureoverlay.secure_overlay.identity.NodeIdentity;
import ru.secureoverlay.secure_overlay.identity.NodeId;
import ru.secureoverlay.secure_overlay.transport.TunnelRpcClient;
import ru.secureoverlay.secure_overlay.tunnel.rpc.*;
import java.nio.ByteBuffer;
import java.util.UUID;

public class TunnelService {
    private final TunnelRpcClient rpcClient;
    private final TunnelStateStore stateStore;
    private final NodeIdentity identity;
    public TunnelService(TunnelRpcClient rpc, TunnelStateStore state,NodeIdentity identity) {
        this.rpcClient=rpc;this.stateStore=state;this.identity=java.util.Objects.requireNonNull(identity);
    }
    public TunnelBuildResponse handleBuild(TunnelBuildRequest request, NodeId peer) {
        boolean reserved=false;
        try {
            TunnelAuthentication.verifyRequest(request,identity.nodeId());
            int position=request.fullRoute().size()-request.remainingRoute().size()-1;
            String expectedPrevious=position==0?request.initiatorNodeId():request.fullRoute().get(position-1).nodeId();
            if(peer==null || !peer.toHex().equals(expectedPrevious)) throw new SecurityException("Wrong authenticated previous hop");
            reserved=stateStore.reserve(request.tunnelId());
            if(!reserved) throw new SecurityException("Duplicate tunnel ID or capacity exhausted");
            stateStore.putPrevious(request.tunnelId(),peer);
            if(request.remainingRoute().isEmpty()) {
                var ephemeral=TunnelCrypto.generateEphemeralKeyPair();
                var key=TunnelCrypto.deriveKey(ephemeral,TunnelCrypto.decodePublicKey(request.initiatorEphemeralPublicKey()),request.tunnelId());
                var response=TunnelAuthentication.signResponse(identity,request,TunnelCrypto.encodePublicKey(ephemeral.getPublic()));
                stateStore.putEndpoint(request.tunnelId(),key,request.initiatorNodeId());
                System.out.printf("[TUNNEL] endpoint=%s tunnel=%s ACTIVE%n",identity.nodeId(),request.tunnelId());
                return response;
            }
            Contact next=ContactMapper.fromDto(request.remainingRoute().getFirst());
            TunnelBuildRequest forwarded=request.forward(request.remainingRoute().subList(1,request.remainingRoute().size()));
            var response=rpcClient.build(next,forwarded);
            TunnelAuthentication.verifyResponse(request,response);
            stateStore.putNextHop(request.tunnelId(),next);
            System.out.printf("[TUNNEL] relay=%s tunnel=%s next=%s ACTIVE%n",identity.nodeId(),request.tunnelId(),next.nodeId());
            return response;
        } catch(Exception e) {
            if(reserved) stateStore.remove(request.tunnelId());
            return new TunnelBuildResponse(request.tunnelId(),false,null,"BUILD_REJECTED: "+e.getClass().getSimpleName());
        }
    }
    public TunnelAck handleData(TunnelDataRequest request, NodeId peer) {
        if(!stateStore.isPrevious(request.tunnelId(),peer)) return new TunnelAck(request.tunnelId(),false,"WRONG_PREVIOUS_HOP");
        Contact next=stateStore.getNextHop(request.tunnelId());
        if(next!=null) {
            try {
                System.out.printf("[TUNNEL] forwarding tunnel=%s next=%s%n",request.tunnelId(),next.nodeId());
                return rpcClient.sendData(next,request);
            } catch(Exception e) { return new TunnelAck(request.tunnelId(),false,"FORWARD_FAILED"); }
        }
        var endpoint=stateStore.endpoint(request.tunnelId());
        if(endpoint==null) return new TunnelAck(request.tunnelId(),false,"UNKNOWN_TUNNEL");
        try {
            byte[] plaintext=TunnelCrypto.decrypt(endpoint.key(),request.tunnelId(),request.encryptedPayload());
            if(plaintext.length<16) throw new SecurityException("Missing authenticated message ID");
            ByteBuffer body=ByteBuffer.wrap(plaintext);
            UUID messageId=new UUID(body.getLong(),body.getLong()); byte[] payload=new byte[body.remaining()];body.get(payload);
            var result=stateStore.deliver(request.tunnelId(),endpoint.sender(),messageId,payload);
            boolean delivered=result==TunnelStateStore.DeliveryResult.NEW || result==TunnelStateStore.DeliveryResult.DUPLICATE;
            String reason=result==TunnelStateStore.DeliveryResult.NEW ? "DELIVERED" : result.name();
            // No second application action on DUPLICATE. Return authenticated prior delivery status for retry.
            System.out.printf("[MESSAGE] tunnel=%s message=%s outcome=%s%n",request.tunnelId(),messageId,reason);
            return new TunnelAck(request.tunnelId(),delivered,reason,messageId,
                    TunnelAuthentication.ackTag(endpoint.key(),request.tunnelId(),messageId,delivered,reason));
        } catch(Exception e) { return new TunnelAck(request.tunnelId(),false,"AUTHENTICATION_FAILED"); }
    }
    public boolean close(UUID id, NodeId peer) {
        if(!stateStore.isPrevious(id,peer)) return false;
        Contact next=stateStore.getNextHop(id);
        if(next!=null) try { rpcClient.closeTunnel(next,id); } catch(Exception ignored) {}
        stateStore.remove(id);
        return true;
    }
}
