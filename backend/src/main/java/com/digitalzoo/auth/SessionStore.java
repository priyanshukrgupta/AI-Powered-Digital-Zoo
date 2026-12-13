package com.digitalzoo.auth;

import java.sql.Timestamp;
import java.time.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SessionStore {
    public record Token(String id,String userId,String familyId,Instant expiresAt,Instant usedAt,Instant revokedAt) { }
    private final JdbcTemplate jdbc;
    public SessionStore(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public static byte[] hash(String raw) {
        try { return MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)); }
        catch(NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    public String family(String userId,Instant now,Instant expires) {
        String id=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO refresh_token_families(id,user_id,created_at,expires_at) VALUES(?,?,?,?)",id,userId,Timestamp.from(now),Timestamp.from(expires)); return id;
    }
    public void token(String userId,String family,String raw,Instant now,Instant expires) {
        jdbc.update("INSERT INTO refresh_tokens(id,user_id,family_id,token_hash,issued_at,expires_at) VALUES(?,?,?,?,?,?)",UUID.randomUUID().toString(),userId,family,hash(raw),Timestamp.from(now),Timestamp.from(expires));
    }
    public Optional<Token> find(String raw) {
        if(raw==null||raw.length()>256||raw.isBlank()) return Optional.empty();
        return jdbc.query("SELECT * FROM refresh_tokens WHERE token_hash=?",(row,n)->new Token(row.getString("id"),row.getString("user_id"),row.getString("family_id"),row.getTimestamp("expires_at").toInstant(),instant(row.getTimestamp("used_at")),instant(row.getTimestamp("revoked_at"))),hash(raw)).stream().findFirst();
    }
    private static Instant instant(Timestamp value) { return value==null?null:value.toInstant(); }
    public boolean lockFamily(String family) {
        return jdbc.query("SELECT revoked_at,expires_at FROM refresh_token_families WHERE id=? FOR UPDATE",
                (row,n)->row.getTimestamp("revoked_at")==null&&row.getTimestamp("expires_at").toInstant().isAfter(Instant.now()),family).stream().findFirst().orElse(false);
    }
    public boolean consume(String token,Instant now) { return jdbc.update("UPDATE refresh_tokens SET used_at=? WHERE id=? AND used_at IS NULL AND revoked_at IS NULL",Timestamp.from(now),token)==1; }
    public void revoke(String family) { jdbc.update("UPDATE refresh_token_families SET revoked_at=COALESCE(revoked_at,UTC_TIMESTAMP(6)) WHERE id=?",family); }
    public void revokeUser(String user) { jdbc.update("UPDATE refresh_token_families SET revoked_at=COALESCE(revoked_at,UTC_TIMESTAMP(6)) WHERE user_id=?",user); }
}
