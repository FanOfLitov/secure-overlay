package ru.secureoverlay.secure_overlay.tunnel;

import ru.secureoverlay.secure_overlay.dht.rpc.ContactDto;
import ru.secureoverlay.secure_overlay.identity.NodeIdentity;
import ru.secureoverlay.secure_overlay.security.tls.PeerIdentityBinding;
import ru.secureoverlay.secure_overlay.identity.NodeId;
import ru.secureoverlay.secure_overlay.tunnel.rpc.*;
import java.io.*;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.*;
import java.nio.charset.StandardCharsets;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/** Domain-separated, length-prefixed signed transcript (wire fields, not JSON text). */
public final class TunnelAuthentication {
    private TunnelAuthentication() {}
    private static void string(DataOutputStream out, String s) throws IOException {
        byte[] bytes = Objects.requireNonNull(s).getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 65536) throw new IllegalArgumentException("Transcript field too large");
        out.writeInt(bytes.length); out.write(bytes);
    }
    private static byte[] transcript(TunnelBuildRequest r, String recipientKey) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            string(out, recipientKey == null ? "secure-overlay/build/request/v1" : "secure-overlay/build/response/v1");
            string(out, r.tunnelId().toString());
            string(out, r.initiatorNodeId()); string(out, r.initiatorIdentityPublicKey());
            string(out, r.destinationNodeId()); string(out, r.initiatorEphemeralPublicKey());
            out.writeInt(r.fullRoute().size());
            for (ContactDto c : r.fullRoute()) { string(out,c.nodeId()); string(out,c.host()); out.writeInt(c.port()); }
            if (recipientKey != null) { string(out,r.initiatorSignature()); string(out,recipientKey); }
        }
        return bytes.toByteArray();
    }
    private static String sign(PrivateKey key, byte[] bytes) throws GeneralSecurityException {
        Signature sig = Signature.getInstance("Ed25519"); sig.initSign(key); sig.update(bytes);
        return Base64.getEncoder().encodeToString(sig.sign());
    }
    private static PublicKey publicKey(String key, String expected) throws GeneralSecurityException, IOException {
        PublicKey pk = KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(key)));
        PeerIdentityBinding.verify(NodeId.fromHex(expected), pk); return pk;
    }
    private static void verify(PublicKey key, byte[] bytes, String signature) throws GeneralSecurityException {
        Signature sig = Signature.getInstance("Ed25519"); sig.initVerify(key); sig.update(bytes);
        if (!sig.verify(Base64.getDecoder().decode(signature))) throw new SignatureException("Tunnel handshake signature invalid");
    }
    public static TunnelBuildRequest signRequest(NodeIdentity sender, UUID id, String ephemeral, List<ContactDto> route) throws Exception {
        validateRoute(sender.nodeId().toHex(), route);
        TunnelBuildRequest unsigned = new TunnelBuildRequest(id, ephemeral, List.copyOf(route.subList(1,route.size())),
                sender.nodeId().toHex(), Base64.getEncoder().encodeToString(sender.keyPair().getPublic().getEncoded()),
                route.getLast().nodeId(), List.copyOf(route), null);
        return new TunnelBuildRequest(id, ephemeral, unsigned.remainingRoute(), unsigned.initiatorNodeId(), unsigned.initiatorIdentityPublicKey(),
                unsigned.destinationNodeId(), unsigned.fullRoute(), sign(sender.keyPair().getPrivate(), transcript(unsigned,null)));
    }
    public static void verifyRequest(TunnelBuildRequest r, NodeId local) throws Exception {
        validateRoute(r.initiatorNodeId(), r.fullRoute());
        if (!r.destinationNodeId().equals(r.fullRoute().getLast().nodeId())) throw new SecurityException("Wrong destination");
        int index = -1;
        for (int i=0;i<r.fullRoute().size();i++) if (r.fullRoute().get(i).nodeId().equals(local.toHex())) index=i;
        if (index<0 || !r.fullRoute().subList(index+1,r.fullRoute().size()).equals(r.remainingRoute()))
            throw new SecurityException("Route suffix does not match signed route");
        verify(publicKey(r.initiatorIdentityPublicKey(),r.initiatorNodeId()), transcript(r,null), r.initiatorSignature());
    }
    private static void validateRoute(String sender, List<ContactDto> route) {
        if (route == null || route.size()<3 || route.size()>16) throw new IllegalArgumentException("Invalid relay count");
        Set<String> ids = new HashSet<>(); ids.add(NodeId.fromHex(sender).toHex());
        for (ContactDto c : route) {
            String id = NodeId.fromHex(c.nodeId()).toHex();
            if (!id.equals(c.nodeId()) || !ids.add(id) || c.host()==null || c.host().isBlank() || c.port()<1 || c.port()>65535)
                throw new IllegalArgumentException("Invalid or repeated route hop");
        }
    }
    public static TunnelBuildResponse signResponse(NodeIdentity recipient, TunnelBuildRequest request, String ephemeral) throws Exception {
        if (!recipient.nodeId().toHex().equals(request.destinationNodeId())) throw new SecurityException("Wrong recipient");
        return new TunnelBuildResponse(request.tunnelId(),true,ephemeral,"BUILT",
                Base64.getEncoder().encodeToString(recipient.keyPair().getPublic().getEncoded()),
                sign(recipient.keyPair().getPrivate(),transcript(request,ephemeral)));
    }
    public static void verifyResponse(TunnelBuildRequest request, TunnelBuildResponse response) throws Exception {
        if (!response.built() || !request.tunnelId().equals(response.tunnelId())) throw new SecurityException("Tunnel build rejected or wrong ID");
        verify(publicKey(response.destinationIdentityPublicKey(), request.destinationNodeId()),
                transcript(request,response.destinationEphemeralPublicKey()),response.destinationSignature());
    }
    public static String ackTag(SecretKey key, UUID tunnel, UUID message, boolean delivered, String reason) throws Exception {
        Mac mac=Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(key.getEncoded(),"HmacSHA256"));
        byte[] ackKey=mac.doFinal("secure-overlay/ack-subkey/v1".getBytes(StandardCharsets.UTF_8));
        mac.init(new SecretKeySpec(ackKey,"HmacSHA256"));
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(bytes)) {
            string(out,"secure-overlay/message-ack/v1"); string(out,tunnel.toString()); string(out,message.toString());
            out.writeBoolean(delivered); string(out,reason);
        }
        return Base64.getEncoder().encodeToString(mac.doFinal(bytes.toByteArray()));
    }
    public static void verifyAck(SecretKey key, UUID tunnel, UUID message, TunnelAck ack) throws Exception {
        if (!tunnel.equals(ack.tunnelId()) || !message.equals(ack.messageId()) || ack.authenticationTag()==null)
            throw new SecurityException("Unauthenticated or mismatched delivery ACK");
        byte[] expected=Base64.getDecoder().decode(ackTag(key,tunnel,message,ack.delivered(),ack.reason()));
        if (!MessageDigest.isEqual(expected,Base64.getDecoder().decode(ack.authenticationTag()))) throw new SecurityException("Invalid ACK authentication tag");
    }
}
