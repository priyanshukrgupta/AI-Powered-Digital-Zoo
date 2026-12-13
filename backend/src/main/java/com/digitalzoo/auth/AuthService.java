package com.digitalzoo.auth;

import com.digitalzoo.audit.AuditService;
import com.digitalzoo.common.ApiException;
import com.digitalzoo.security.*;
import com.digitalzoo.user.persistence.jpa.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    public record Issue(AuthDtos.AuthResponse response,String refreshToken,String error) {
        @Override public String toString() { return "Issue[credentials redacted]"; }
    }
    private final UserRepository users; private final RoleRepository roles; private final PasswordEncoder passwords;
    private final JwtEncoder jwt; private final AuthSettings settings; private final SessionStore sessions;
    private final IdentityService identity; private final AuditService audit; private final JdbcTemplate jdbc;
    private final AuthMailService mail; private final String dummy;
    public AuthService(UserRepository users,RoleRepository roles,PasswordEncoder passwords,JwtEncoder jwt,AuthSettings settings,
            SessionStore sessions,IdentityService identity,AuditService audit,JdbcTemplate jdbc,AuthMailService mail) {
        this.users=users;this.roles=roles;this.passwords=passwords;this.jwt=jwt;this.settings=settings;this.sessions=sessions;
        this.identity=identity;this.audit=audit;this.jdbc=jdbc;this.mail=mail;this.dummy=passwords.encode("invalid-account-timing-placeholder");
    }
    public static String normalize(String email) { return email.strip().toLowerCase(Locale.ROOT); }
    public static void validatePassword(String password) {
        if(password==null||password.length()<12||password.getBytes(StandardCharsets.UTF_8).length>72)
            throw new ApiException(400,"INVALID_PASSWORD","Use at least 12 characters and no more than 72 UTF-8 bytes");
    }
    @Transactional
    public Issue register(AuthDtos.Register request) {
        validatePassword(request.password()); String email=normalize(request.email());
        if(users.findByEmailNormalized(email).isPresent()) throw ApiException.conflict("This email address is already registered");
        var user=new UserEntity();user.email=email;user.emailNormalized=email;user.displayName=request.displayName().strip();
        user.passwordHash=passwords.encode(request.password());user.roles.add(roles.findByCode("VISITOR").orElseThrow());
        users.saveAndFlush(user);jdbc.update("INSERT INTO visitor_profiles(user_id,preferred_language) VALUES(?,'en')",user.id);
        audit.record(user.id,"REGISTER","AUTH","USER",user.id);return newSession(user);
    }
    @Transactional
    public Issue login(AuthDtos.Login request) {
        if(request.password().getBytes(StandardCharsets.UTF_8).length>72) return new Issue(null,null,"Invalid email or password");
        var candidate=users.findByEmailNormalized(normalize(request.email()));
        boolean correct=passwords.matches(request.password(),candidate.map(u->u.passwordHash).orElse(dummy));
        if(!correct||candidate.isEmpty()||!candidate.get().status.equals("ACTIVE")) {
            audit.record(null,"LOGIN_REJECTED","AUTH","USER",null);return new Issue(null,null,"Invalid email or password");
        }
        var user=users.lockById(candidate.get().id).orElseThrow();
        if(!user.status.equals("ACTIVE")||!passwords.matches(request.password(),user.passwordHash)) return new Issue(null,null,"Invalid email or password");
        user.lastLoginAt=Instant.now();audit.record(user.id,"LOGIN","AUTH","USER",user.id);return newSession(user);
    }
    private Issue newSession(UserEntity user) {
        Instant now=Instant.now(),expires=now.plus(Duration.ofDays(settings.refreshDays()));
        return issue(user,sessions.family(user.id,now,expires),now,expires);
    }
    private Issue issue(UserEntity user,String family,Instant now,Instant expires) {
        String raw=AuthCryptography.opaqueToken();sessions.token(user.id,family,raw,now,expires);
        var claims=JwtClaimsSet.builder().issuer(settings.issuer()).audience(List.of(settings.audience())).subject(user.id)
                .issuedAt(now).expiresAt(now.plusSeconds(settings.accessSeconds())).id(UUID.randomUUID().toString())
                .claim("security_version",user.securityVersion).claim("sid",family).build();
        String access=jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),claims)).getTokenValue();
        return new Issue(new AuthDtos.AuthResponse(access,settings.accessSeconds(),view(user)),raw,null);
    }
    @Transactional
    public Issue refresh(String raw) {
        var found=sessions.find(raw); if(found.isEmpty()) return invalid();
        var token=found.get();var user=users.lockById(token.userId()).orElseThrow();
        boolean active=sessions.lockFamily(token.familyId());Instant now=Instant.now();
        if(!active||!user.status.equals("ACTIVE")||!token.expiresAt().isAfter(now)||!sessions.consume(token.id(),now)) {
            sessions.revoke(token.familyId());audit.record(user.id,"REFRESH_REJECTED_FAMILY_REVOKED","AUTH","USER",user.id);return invalid();
        }
        return issue(user,token.familyId(),now,token.expiresAt());
    }
    private Issue invalid() { return new Issue(null,null,"Session expired or revoked; sign in again"); }
    @Transactional
    public void logout(String raw) {
        sessions.find(raw).ifPresent(token->{users.lockById(token.userId());sessions.lockFamily(token.familyId());sessions.revoke(token.familyId());audit.record(token.userId(),"LOGOUT","AUTH","USER",token.userId());});
    }
    @Transactional(readOnly=true) public AuthDtos.UserView me(String id) { return view(users.findById(id).orElseThrow(()->ApiException.notFound("Account"))); }
    public AuthDtos.UserView view(UserEntity user) {
        var principal=identity.view(user);var language=jdbc.queryForList("SELECT preferred_language FROM visitor_profiles WHERE user_id=?",String.class,user.id);
        return new AuthDtos.UserView(user.id,user.email,user.displayName,user.phone,language.isEmpty()?"en":language.getFirst(),user.status,principal.roles(),principal.permissions(),user.permissions.stream().map(p->p.code).collect(java.util.stream.Collectors.toSet()),user.version);
    }
    @Transactional public AuthDtos.UserView update(String id,AuthDtos.ProfileUpdate request) {
        var user=users.lockById(id).orElseThrow(()->ApiException.notFound("Account"));
        user.displayName=request.displayName().strip();user.phone=request.phone();
        if(request.preferredLanguage()!=null) jdbc.update("UPDATE visitor_profiles SET preferred_language=? WHERE user_id=?",request.preferredLanguage(),id);
        users.flush();audit.record(id,"PROFILE_UPDATED","AUTH","USER",id);return view(user);
    }
    @Transactional public void changePassword(String id,AuthDtos.ChangePassword request) {
        validatePassword(request.newPassword());var user=users.lockById(id).orElseThrow();
        if(!passwords.matches(request.currentPassword(),user.passwordHash)) throw new ApiException(400,"INVALID_PASSWORD","The current password is incorrect");
        user.passwordHash=passwords.encode(request.newPassword());user.securityVersion++;sessions.revokeUser(id);
        jdbc.update("UPDATE account_action_tokens SET consumed_at=UTC_TIMESTAMP(6) WHERE user_id=? AND consumed_at IS NULL",id);
        audit.record(id,"PASSWORD_CHANGED","AUTH","USER",id);
    }
    @Transactional public void forgot(String email) {
        mail.requireConfigured();
        users.findByEmailNormalized(normalize(email)).filter(u->u.status.equals("ACTIVE")).ifPresent(u->action(u,"PASSWORD_RESET",Duration.ofMinutes(30)));
    }
    public void action(UserEntity user,String purpose,Duration duration) {
        users.lockById(user.id).orElseThrow();
        jdbc.update("UPDATE account_action_tokens SET consumed_at=UTC_TIMESTAMP(6) WHERE user_id=? AND purpose=? AND consumed_at IS NULL",user.id,purpose);
        String raw=AuthCryptography.opaqueToken();Instant now=Instant.now();
        String actionId=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO account_action_tokens(id,user_id,purpose,token_hash,created_at,expires_at) VALUES(?,?,?,?,?,?)",actionId,user.id,purpose,SessionStore.hash(raw),Timestamp.from(now),Timestamp.from(now.plus(duration)));
        String route=purpose.equals("STAFF_ACTIVATION")?"/activate-staff":"/reset-password";
        String body="AI-Powered Digital Zoo\n\nUse this one-time link before it expires:\n"+settings.frontendUrl()+route+"?token="+raw;
        if(purpose.equals("STAFF_ACTIVATION")) body+="\n\nThis link expires at "+now.plus(duration)+" (UTC) and can be used once. Choose your own password on the page; no password is sent by email.";
        boolean administrator=user.roles.stream().anyMatch(role->role.code.equals("ADMIN"));
        mail.enqueue(user.email,purpose.equals("STAFF_ACTIVATION")?administrator?"Activate your Admin account":"Activate your staff account":"Reset your password",body,now.plus(duration),actionId);
    }
    @Transactional public void reset(AuthDtos.Reset request,String purpose) {
        validatePassword(request.password());
        var rows=jdbc.queryForList("SELECT user_id,id FROM account_action_tokens WHERE token_hash=? AND purpose=?",SessionStore.hash(request.token()),purpose);
        if(rows.isEmpty()) throw invalidAction();
        var user=users.lockById((String)rows.getFirst().get("user_id")).orElseThrow();
        if(purpose.equals("STAFF_ACTIVATION")&&!user.status.equals("PENDING_ACTIVATION")) throw invalidAction();
        int consumed=jdbc.update("UPDATE account_action_tokens SET consumed_at=UTC_TIMESTAMP(6) WHERE id=? AND consumed_at IS NULL AND expires_at>UTC_TIMESTAMP(6)",rows.getFirst().get("id"));
        if(consumed!=1||user.status.equals("INACTIVE")) throw invalidAction();
        if(purpose.equals("STAFF_ACTIVATION")) {
            user.status="ACTIVE";
            jdbc.update("UPDATE account_action_tokens SET activated_at=UTC_TIMESTAMP(6) WHERE id=?",rows.getFirst().get("id"));
        }
        user.passwordHash=passwords.encode(request.password());user.securityVersion++;sessions.revokeUser(user.id);
        jdbc.update("UPDATE account_action_tokens SET consumed_at=UTC_TIMESTAMP(6) WHERE user_id=? AND consumed_at IS NULL",user.id);
        audit.record(user.id,purpose.equals("STAFF_ACTIVATION")?user.roles.stream().anyMatch(role->role.code.equals("ADMIN"))?"ADMIN_ACTIVATED":"STAFF_ACTIVATED":"PASSWORD_RESET","AUTH","USER",user.id);
    }
    private ApiException invalidAction() { return new ApiException(400,"INVALID_ACTION_TOKEN","This link is invalid, expired, or has already been used"); }
}
