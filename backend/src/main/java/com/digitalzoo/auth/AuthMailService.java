package com.digitalzoo.auth;

import com.digitalzoo.common.ApiException;
import com.digitalzoo.security.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.core.env.Environment;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class AuthMailService {
    private final JdbcTemplate jdbc;private final AuthSettings settings;private final ObjectMapper json;
    private final ObjectProvider<JavaMailSender> smtp;private final byte[] encryptionKey;private final boolean worker;
    private final Environment environment;
    public AuthMailService(JdbcTemplate jdbc,AuthSettings settings,ObjectMapper json,ObjectProvider<JavaMailSender> smtp,
            @Value("${app.auth.mail-worker-enabled:true}") boolean worker,Environment environment) {
        this.jdbc=jdbc;this.settings=settings;this.json=json;this.smtp=smtp;this.worker=worker;
        this.environment=environment;
        encryptionKey=AuthCryptography.key(settings.encryptionKey());
        if(encryptionKey.length!=32) throw new IllegalStateException("Mail encryption key must contain exactly 32 random bytes");
    }
    public void requireConfigured() {
        if(deliveryChannel().equals("DISABLED")) throw new ApiException(503,"MAIL_NOT_CONFIGURED","Account email delivery is not configured");
    }
    public record DeliveryConfiguration(String channel,boolean configured) { }
    private boolean supplied(String name) { String value=environment.getProperty(name);return value!=null&&!value.isBlank(); }
    public String deliveryChannel() {
        return switch(settings.mailMode().toLowerCase(Locale.ROOT)) {
            case "file" -> "LOCAL_FILE";
            case "smtp" -> "SMTP";
            case "auto" -> supplied("spring.mail.host")||supplied("spring.mail.username")||supplied("spring.mail.password")?"SMTP":"LOCAL_FILE";
            default -> "DISABLED";
        };
    }
    public DeliveryConfiguration configuration() {
        String channel=deliveryChannel();
        return new DeliveryConfiguration(channel,channel.equals("LOCAL_FILE")||channel.equals("SMTP")&&smtpConfigured());
    }
    private boolean smtpConfigured() {
        return supplied("spring.mail.host")&&supplied("spring.mail.username")&&supplied("spring.mail.password")&&smtp.getIfAvailable()!=null;
    }
    public void enqueue(String recipient,String subject,String body,Instant expires,String actionId) {
        requireConfigured();
        try {
            String payload=encrypt(json.writeValueAsString(Map.of("subject",subject,"body",body)));
            jdbc.update("INSERT INTO auth_mail_outbox(id,recipient,encrypted_payload,created_at,expires_at,next_attempt_at,action_token_id,delivery_channel) VALUES(?,?,?,UTC_TIMESTAMP(6),?,UTC_TIMESTAMP(6),?,?)",
                    UUID.randomUUID().toString(),recipient,payload,Timestamp.from(expires),actionId,deliveryChannel());
        } catch(Exception e) { throw new ApiException(503,"MAIL_QUEUE_UNAVAILABLE","Account email could not be queued; try again"); }
    }
    private String encrypt(String text) throws Exception {
        byte[] iv=new byte[12];new SecureRandom().nextBytes(iv);Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(encryptionKey,"AES"),new GCMParameterSpec(128,iv));
        byte[] encrypted=cipher.doFinal(text.getBytes(StandardCharsets.UTF_8));byte[] output=new byte[iv.length+encrypted.length];
        System.arraycopy(iv,0,output,0,iv.length);System.arraycopy(encrypted,0,output,iv.length,encrypted.length);
        return Base64.getEncoder().encodeToString(output);
    }
    private Map<?,?> decrypt(String text) throws Exception {
        byte[] bytes=Base64.getDecoder().decode(text);Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(encryptionKey,"AES"),new GCMParameterSpec(128,Arrays.copyOf(bytes,12)));
        return json.readValue(cipher.doFinal(Arrays.copyOfRange(bytes,12,bytes.length)),Map.class);
    }
    @Scheduled(fixedDelayString="${app.auth.mail-poll-ms:10000}")
    public void poll() { if(worker) deliverPending(); }
    public void deliverPending() {
        if(deliveryChannel().equals("DISABLED")) return;
        jdbc.update("UPDATE auth_mail_outbox m LEFT JOIN account_action_tokens t ON t.id=m.action_token_id SET m.status='EXPIRED',m.encrypted_payload=NULL,m.lease_token=NULL,m.lease_until=NULL WHERE m.status IN ('PENDING','FAILED') AND (m.expires_at<=UTC_TIMESTAMP(6) OR t.expires_at<=UTC_TIMESTAMP(6) OR t.consumed_at IS NOT NULL)");
        var jobs=jdbc.queryForList("SELECT id FROM auth_mail_outbox WHERE status IN ('PENDING','FAILED') AND attempts<10 AND next_attempt_at<=UTC_TIMESTAMP(6) AND (lease_until IS NULL OR lease_until<=UTC_TIMESTAMP(6)) ORDER BY created_at LIMIT 10");
        for(var job:jobs) {
            String id=(String)job.get("id"),lease=UUID.randomUUID().toString();
            if(jdbc.update("UPDATE auth_mail_outbox SET attempts=attempts+1,lease_token=?,lease_until=DATE_ADD(UTC_TIMESTAMP(6),INTERVAL 2 MINUTE),next_attempt_at=DATE_ADD(UTC_TIMESTAMP(6),INTERVAL 1 MINUTE) WHERE id=? AND status IN ('PENDING','FAILED') AND attempts<10 AND expires_at>UTC_TIMESTAMP(6) AND next_attempt_at<=UTC_TIMESTAMP(6) AND (lease_until IS NULL OR lease_until<=UTC_TIMESTAMP(6))",lease,id)!=1) continue;
            try {
                var owned=jdbc.queryForList("SELECT m.recipient,m.encrypted_payload,m.delivery_channel FROM auth_mail_outbox m LEFT JOIN account_action_tokens t ON t.id=m.action_token_id WHERE m.id=? AND m.lease_token=? AND m.status IN ('PENDING','FAILED') AND (m.action_token_id IS NULL OR (t.consumed_at IS NULL AND t.expires_at>UTC_TIMESTAMP(6)))",id,lease);
                if(owned.isEmpty()) continue;
                var messageJob=owned.getFirst();
                String channel=(String)messageJob.get("delivery_channel");
                if(channel==null) {
                    // Never turn an untracked historical file intent into a real
                    // external email merely because SMTP was enabled later.
                    if(!deliveryChannel().equals("LOCAL_FILE")) throw new DeliveryFailure("LEGACY_DELIVERY_UNTRACKED");
                    channel="LOCAL_FILE";
                }
                jdbc.update("UPDATE auth_mail_outbox SET delivery_channel=? WHERE id=? AND lease_token=?",channel,id,lease);
                Map<?,?> payload=decrypt((String)messageJob.get("encrypted_payload"));String recipient=(String)messageJob.get("recipient");
                String subject=(String)payload.get("subject"),body=(String)payload.get("body");
                if(channel.equals("LOCAL_FILE")) {
                    Path directory=Path.of(settings.mailDirectory()).toAbsolutePath().normalize();Files.createDirectories(directory);
                    if(Files.isSymbolicLink(directory)) throw new IllegalStateException("Unsafe mail directory");
                    Path destination=directory.resolve(id+".txt");
                    if(!Files.exists(destination)) {
                        Path temporary=Files.createTempFile(directory,"delivery-",".tmp");
                        try { Files.writeString(temporary,"DEVELOPMENT FILE DELIVERY — not external email\nTo: "+recipient+"\nSubject: "+subject+"\n\n"+body,StandardCharsets.UTF_8);
                            Files.move(temporary,destination,StandardCopyOption.ATOMIC_MOVE);
                        } finally { Files.deleteIfExists(temporary); }
                    }
                } else if(channel.equals("SMTP")) {
                    if(!deliveryChannel().equals("SMTP")) throw new DeliveryFailure("SMTP_DELIVERY_PAUSED");
                    if(!smtpConfigured()) throw new DeliveryFailure("SMTP_NOT_CONFIGURED");
                    JavaMailSender sender=smtp.getObject();
                    if(sender instanceof JavaMailSenderImpl implementation) {
                        implementation.getSession().setDebug(false);
                        implementation.getJavaMailProperties().setProperty("mail.debug.auth","false");
                    }
                    var message=new SimpleMailMessage();message.setFrom(settings.mailFrom());message.setTo(recipient);message.setSubject(subject);message.setText(body);sender.send(message);
                } else throw new IllegalStateException("Mail disabled");
                // JavaMailSender.send returns only after SMTP accepts DATA. A
                // file acknowledgement remains a distinct channel in the UI.
                jdbc.update("UPDATE auth_mail_outbox SET status='SENT',delivered_at=UTC_TIMESTAMP(6),encrypted_payload=NULL,last_error_code=NULL,lease_token=NULL,lease_until=NULL WHERE id=? AND lease_token=? AND status IN ('PENDING','FAILED')",id,lease);
            } catch(Exception failure) {
                String code=failure instanceof DeliveryFailure safe?safe.code:failure instanceof MailAuthenticationException?"SMTP_AUTHENTICATION_FAILED":failure instanceof MailSendException?"SMTP_CONNECTION_OR_SEND_FAILED":"DELIVERY_FAILED";
                // Never persist/log raw SMTP exceptions: they may contain
                // credentials, addresses, protocol text or activation links.
                jdbc.update("UPDATE auth_mail_outbox SET last_error_code=?,status='FAILED',lease_token=NULL,lease_until=NULL WHERE id=? AND lease_token=? AND status IN ('PENDING','FAILED')",code,id,lease);
            }
        }
    }
    private static final class DeliveryFailure extends RuntimeException {
        private final String code;
        DeliveryFailure(String code) { super("Account delivery failed");this.code=code; }
    }
}
