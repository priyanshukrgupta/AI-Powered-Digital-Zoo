package com.digitalzoo.security;

import com.digitalzoo.user.persistence.jpa.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IdentityService {
    private final UserRepository users; private final JdbcTemplate jdbc;
    public IdentityService(UserRepository users,JdbcTemplate jdbc) { this.users=users; this.jdbc=jdbc; }
    @Transactional(readOnly=true)
    public UsernamePasswordAuthenticationToken authenticate(Jwt jwt) {
        var user=users.findById(jwt.getSubject()).orElseThrow(this::invalid);
        Number revision=jwt.getClaim("security_version"); String session=jwt.getClaimAsString("sid");
        if(!"ACTIVE".equals(user.status)||revision==null||revision.longValue()!=user.securityVersion||session==null) throw invalid();
        Integer active=jdbc.queryForObject("SELECT COUNT(*) FROM refresh_token_families WHERE id=? AND user_id=? AND revoked_at IS NULL AND expires_at>UTC_TIMESTAMP(6)",Integer.class,session,user.id);
        if(active==null||active!=1) throw invalid();
        CurrentUser principal=view(user);
        var authorities=new ArrayList<SimpleGrantedAuthority>();
        principal.roles().forEach(role->authorities.add(new SimpleGrantedAuthority("ROLE_"+role)));
        principal.permissions().forEach(permission->authorities.add(new SimpleGrantedAuthority(permission)));
        return new UsernamePasswordAuthenticationToken(principal,null,authorities);
    }
    public CurrentUser view(UserEntity user) {
        Set<String> roles=new TreeSet<>(),permissions=new TreeSet<>();
        user.roles.forEach(role->{ roles.add(role.code); role.permissions.forEach(p->permissions.add(p.code)); });
        user.permissions.forEach(p->permissions.add(p.code));
        return new CurrentUser(user.id,user.email,user.displayName,Set.copyOf(roles),Set.copyOf(permissions));
    }
    private OAuth2AuthenticationException invalid() { return new OAuth2AuthenticationException(new OAuth2Error("invalid_token","Session is no longer valid",null)); }
}
