package com.digitalzoo.ticket;

import com.digitalzoo.common.ApiException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class TicketSigner {
    private final Map<String,byte[]> keys=new HashMap<>();private final String current;
    public TicketSigner(@Value("${app.tickets.key-id:stage1-v1}") String current,@Value("${app.tickets.signing-key:}") String secret,@Value("#{${app.tickets.previous-keys:{}}}") Map<String,String> previous) {
        this.current=current;if(previous!=null) previous.forEach((id,key)->keys.put(id,key(key)));keys.put(current,key(secret));
        if(!current.matches("[A-Za-z0-9_-]{1,40}")) throw new IllegalStateException("Ticket key id is invalid");
    }
    private byte[] key(String value) { try { byte[] key=HexFormat.of().parseHex(value);if(key.length<32) throw new IllegalArgumentException();return key; }catch(IllegalArgumentException invalid){throw new IllegalStateException("Configure a persistent ticket signing key of at least 32 bytes");} }
    public String currentKeyId(){return current;}
    private String signature(String id,String date,String kid) { try { var mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(keys.get(kid),"HmacSHA256"));return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(("DZ1|ai-powered-digital-zoo|"+id+"|"+date+"|"+kid).getBytes(StandardCharsets.US_ASCII))); }catch(Exception failure){throw new IllegalStateException("Ticket signature failed");} }
    public String sign(String id,LocalDate date,String kid) { if(!keys.containsKey(kid)) throw new ApiException(503,"TICKET_KEY_UNAVAILABLE","The ticket signing key is unavailable");return "DZ1."+id+"."+date+"."+kid+"."+signature(id,date.toString(),kid); }
    public Payload verify(String token) {
        try { String[] parts=token.split("\\.");if(parts.length!=5||!parts[0].equals("DZ1")||!keys.containsKey(parts[3])) throw new IllegalArgumentException();UUID.fromString(parts[1]);LocalDate date=LocalDate.parse(parts[2]);
            if(!java.security.MessageDigest.isEqual(signature(parts[1],parts[2],parts[3]).getBytes(StandardCharsets.US_ASCII),parts[4].getBytes(StandardCharsets.US_ASCII))) throw new IllegalArgumentException();return new Payload(parts[1],date,parts[3]);
        }catch(Exception invalid){throw new ApiException(400,"INVALID_TICKET_SIGNATURE","The QR payload is invalid or its signing key is unavailable");}
    }
    public record Payload(String id,LocalDate date,String keyId) { }
}
