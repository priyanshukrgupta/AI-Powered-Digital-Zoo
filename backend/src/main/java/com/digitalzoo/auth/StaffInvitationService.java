package com.digitalzoo.auth;

import com.digitalzoo.audit.AuditService;
import com.digitalzoo.common.ApiException;
import com.digitalzoo.user.persistence.jpa.UserRepository;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StaffInvitationService {
    public record Invitation(String status,String channel,String delivery,Instant expiresAt,Instant deliveredAt,String errorCode) { }
    private final JdbcTemplate jdbc;private final UserRepository users;private final AuthService auth;private final AuditService audit;private final Clock clock;
    public StaffInvitationService(JdbcTemplate jdbc,UserRepository users,AuthService auth,AuditService audit,Clock clock) {
        this.jdbc=jdbc;this.users=users;this.auth=auth;this.audit=audit;this.clock=clock;
    }
    public void addStatuses(List<Map<String,Object>> accounts) {
        accounts.forEach(row->row.put("invitation",null));
        if(accounts.isEmpty()) return;
        String placeholders=String.join(",",Collections.nCopies(accounts.size(),"?"));
        var invitations=jdbc.queryForList("SELECT t.user_id,t.consumed_at,t.activated_at,t.expires_at,m.id AS mail_id,m.status AS mail_status,m.delivery_channel,m.delivered_at,m.last_error_code FROM account_action_tokens t LEFT JOIN auth_mail_outbox m ON m.action_token_id=t.id WHERE t.user_id IN ("+placeholders+") AND t.purpose='STAFF_ACTIVATION' AND t.id=(SELECT latest.id FROM account_action_tokens latest WHERE latest.user_id=t.user_id AND latest.purpose='STAFF_ACTIVATION' ORDER BY latest.created_at DESC,latest.id DESC LIMIT 1)",accounts.stream().map(row->row.get("id")).toArray());
        Map<String,Invitation> byUser=new HashMap<>();
        for(var row:invitations) {
            Instant expiry=instant(row.get("expires_at"));
            Instant delivered=instant(row.get("delivered_at"));
            String channel=row.get("delivery_channel") instanceof String value?value:"UNRECORDED";
            String mailStatus=Objects.toString(row.get("mail_status"),"");
            boolean fileReady=channel.equals("LOCAL_FILE")&&mailStatus.equals("SENT")&&delivered!=null;
            boolean smtpAccepted=channel.equals("SMTP")&&mailStatus.equals("SENT")&&delivered!=null;
            String state;
            if(row.get("activated_at")!=null) state="ACTIVATED";
            else if(row.get("mail_id")==null&&row.get("consumed_at")!=null) state=null; // Unknown historical outcome, never invent one.
            else if(!expiry.isAfter(clock.instant())) state="EXPIRED";
            else if(row.get("consumed_at")!=null||mailStatus.equals("FAILED")) state="FAILED";
            else state=smtpAccepted?"SENT":"PENDING";
            String error=Objects.toString(row.get("last_error_code"),null);
            if(error!=null&&!Set.of("SMTP_NOT_CONFIGURED","SMTP_AUTHENTICATION_FAILED","SMTP_CONNECTION_OR_SEND_FAILED","SMTP_DELIVERY_PAUSED","LEGACY_DELIVERY_UNTRACKED","DELIVERY_FAILED").contains(error)) error="DELIVERY_FAILED";
            byUser.put((String)row.get("user_id"),new Invitation(state,channel,fileReady?"FILE_READY":smtpAccepted?"SMTP_ACCEPTED":mailStatus.equals("FAILED")?"FAILED":channel.equals("UNRECORDED")?"UNRECORDED":"QUEUED",expiry,delivered,error));
        }
        accounts.forEach(row->row.put("invitation",byUser.get((String)row.get("id"))));
    }
    private static Instant instant(Object value) {
        if(value==null) return null;
        if(value instanceof Timestamp timestamp) return timestamp.toInstant();
        if(value instanceof LocalDateTime local) return local.toInstant(ZoneOffset.UTC);
        return (Instant)value;
    }
    @Transactional public void resend(String actor,String id) {
        var user=users.lockById(id).orElseThrow(()->ApiException.notFound("Invited account"));
        boolean administrator=user.roles.stream().anyMatch(role->role.code.equals("ADMIN"));
        if(!user.status.equals("PENDING_ACTIVATION")||(!administrator&&jdbc.queryForObject("SELECT COUNT(*) FROM staff_profiles WHERE user_id=?",Integer.class,id)!=1)) {
            throw ApiException.conflict("Only an invited Admin or staff account awaiting activation can receive a replacement invitation");
        }
        // Retain history and the account. Replace only outstanding invitation
        // intents; a previously issued link is invalidated by auth.action.
        jdbc.update("UPDATE auth_mail_outbox m JOIN account_action_tokens t ON t.id=m.action_token_id SET m.status='EXPIRED',m.encrypted_payload=NULL,m.lease_token=NULL,m.lease_until=NULL WHERE t.user_id=? AND t.purpose='STAFF_ACTIVATION' AND m.status IN ('PENDING','FAILED')",id);
        auth.action(user,"STAFF_ACTIVATION",Duration.ofHours(48));
        audit.record(actor,administrator?"ADMIN_INVITATION_REISSUED":"STAFF_INVITATION_REISSUED","USER","USER",id);
    }
}
