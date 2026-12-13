package com.digitalzoo.user;

import com.digitalzoo.auth.*;
import com.digitalzoo.audit.AuditService;
import com.digitalzoo.common.ApiException;
import com.digitalzoo.security.*;
import com.digitalzoo.user.persistence.jpa.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserAdministration {
    private final UserRepository users;private final RoleRepository roles;private final PermissionRepository permissions;
    private final AuthService auth;private final PasswordEncoder passwords;private final SessionStore sessions;
    private final AuditService audit;private final JdbcTemplate jdbc;
    public UserAdministration(UserRepository users,RoleRepository roles,PermissionRepository permissions,AuthService auth,
            PasswordEncoder passwords,SessionStore sessions,AuditService audit,JdbcTemplate jdbc) {
        this.users=users;this.roles=roles;this.permissions=permissions;this.auth=auth;this.passwords=passwords;this.sessions=sessions;this.audit=audit;this.jdbc=jdbc;
    }
    @Transactional public AuthDtos.UserView bootstrap(String email,String displayName,String password) {
        roles.lockAdministration();
        if(jdbc.queryForObject("SELECT COUNT(*) FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE r.code='ADMIN'",Integer.class)>0)
            throw ApiException.conflict("An administrator already exists; bootstrap cannot be reused");
        AuthService.validatePassword(password);var user=create(email,displayName,password);
        user.roles.add(roles.findByCode("ADMIN").orElseThrow());users.saveAndFlush(user);
        audit.record(user.id,"FIRST_ADMIN_INITIALIZED","USER","USER",user.id);return auth.view(user);
    }
    private UserEntity create(String email,String name,String password) {
        String normalized=AuthService.normalize(email);
        if(users.findByEmailNormalized(normalized).isPresent()) throw ApiException.conflict("This email is already registered");
        var user=new UserEntity();user.email=normalized;user.emailNormalized=normalized;user.displayName=name.strip();user.passwordHash=passwords.encode(password);return user;
    }
    @Transactional public AuthDtos.UserView staff(String actor,UserController.StaffRequest request) {
        var user=create(request.email(),request.displayName(),AuthCryptography.opaqueToken());
        user.status="PENDING_ACTIVATION";user.roles.add(roles.findByCode("STAFF").orElseThrow());
        user.permissions.addAll(resolvePermissions(request.permissions()));users.saveAndFlush(user);
        jdbc.update("INSERT INTO staff_profiles(id,user_id,staff_number,designation,employment_start) VALUES(?,?,?,?,?)",UUID.randomUUID().toString(),user.id,request.staffNumber().strip(),request.designation(),request.employmentStart());
        auth.action(user,"STAFF_ACTIVATION",Duration.ofHours(48));audit.record(actor,"STAFF_PROVISIONED","USER","USER",user.id);return auth.view(user);
    }
    @Transactional public AuthDtos.UserView administrator(String actor,UserController.AdminRequest request) {
        roles.lockAdministration();
        var user=create(request.email(),request.displayName(),AuthCryptography.opaqueToken());
        user.status="PENDING_ACTIVATION";user.roles.add(roles.findByCode("ADMIN").orElseThrow());users.saveAndFlush(user);
        // Reuse the existing single-use account activation purpose/route and
        // encrypted mail outbox. An Admin does not need a staff employment profile.
        auth.action(user,"STAFF_ACTIVATION",Duration.ofHours(48));
        audit.record(actor,"ADMIN_INVITED","USER","USER",user.id);return auth.view(user);
    }
    @Transactional public AuthDtos.UserView status(String actor,String id,String status) {
        roles.lockAdministration();var user=users.lockById(id).orElseThrow(()->ApiException.notFound("Account"));
        if(user.status.equals("PENDING_ACTIVATION")&&status.equals("ACTIVE")) throw ApiException.conflict("Invited accounts must activate and choose a password using the invitation link");
        if(status.equals("INACTIVE")) protectLastAdmin(user,false);
        user.status=status;user.securityVersion++;sessions.revokeUser(id);
        if(status.equals("INACTIVE")) jdbc.update("UPDATE account_action_tokens SET consumed_at=UTC_TIMESTAMP(6) WHERE user_id=? AND consumed_at IS NULL",id);
        jdbc.update("UPDATE staff_profiles SET active=? WHERE user_id=?",status.equals("ACTIVE"),id);
        users.flush();audit.record(actor,"ACCOUNT_"+status,"USER","USER",id);return auth.view(user);
    }
    private void protectLastAdmin(UserEntity user,boolean retainingAdmin) {
        if(!retainingAdmin&&user.status.equals("ACTIVE")&&user.roles.stream().anyMatch(r->r.code.equals("ADMIN"))) {
            int count=jdbc.queryForObject("SELECT COUNT(*) FROM users u JOIN user_roles ur ON u.id=ur.user_id JOIN roles r ON r.id=ur.role_id WHERE u.status='ACTIVE' AND r.code='ADMIN'",Integer.class);
            if(count<=1) throw ApiException.conflict("The last active administrator cannot be removed or deactivated");
        }
    }
    @Transactional public AuthDtos.UserView grants(String actor,String id,Set<String> roleCodes,Set<String> permissionCodes) {
        roles.lockAdministration();var user=users.lockById(id).orElseThrow(()->ApiException.notFound("Account"));
        if(roleCodes!=null) {
            if(roleCodes.isEmpty()||!Set.of("ADMIN","STAFF","VISITOR").containsAll(roleCodes)) throw new ApiException(400,"INVALID_ROLES","Select supported application roles");
            protectLastAdmin(user,roleCodes.contains("ADMIN"));
            if(roleCodes.contains("STAFF")&&jdbc.queryForObject("SELECT COUNT(*) FROM staff_profiles WHERE user_id=?",Integer.class,id)==0)
                throw ApiException.conflict("Provision a staff profile before granting STAFF");
            user.roles.clear();roleCodes.forEach(code->user.roles.add(roles.findByCode(code).orElseThrow()));
            if(roleCodes.contains("VISITOR")) jdbc.update("INSERT IGNORE INTO visitor_profiles(user_id,preferred_language) VALUES(?,'en')",id);
        }
        if(permissionCodes!=null) { user.permissions.clear();user.permissions.addAll(resolvePermissions(permissionCodes)); }
        user.securityVersion++;sessions.revokeUser(id);users.flush();audit.record(actor,"ACCOUNT_GRANTS_UPDATED","USER","USER",id);return auth.view(user);
    }
    private List<PermissionEntity> resolvePermissions(Set<String> codes) {
        if(codes==null||codes.isEmpty()) return List.of();var found=permissions.findByCodeIn(codes);
        if(found.size()!=codes.size()) throw new ApiException(400,"INVALID_PERMISSION","One or more permissions are not supported");return found;
    }
    @Transactional public void rolePermissions(String actor,String roleId,Set<String> codes) {
        roles.lockAdministration();var role=roles.findById(roleId).orElseThrow(()->ApiException.notFound("Role"));
        if(role.code.equals("ADMIN")&&!codes.contains("user.manage")) throw ApiException.conflict("Administrators must retain account-management authority");
        role.permissions.clear();role.permissions.addAll(resolvePermissions(codes));
        jdbc.update("UPDATE users SET security_version=security_version+1,version=version+1,updated_at=UTC_TIMESTAMP(6) WHERE id IN (SELECT user_id FROM user_roles WHERE role_id=?)",roleId);
        audit.record(actor,"ROLE_PERMISSIONS_UPDATED","USER","ROLE",roleId);
    }
}
