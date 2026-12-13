package com.digitalzoo.security;

import com.digitalzoo.common.ApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class ResourceAccess {
    private final JdbcTemplate jdbc;
    public ResourceAccess(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public boolean administrator(CurrentUser user) { return user!=null&&user.roles().contains("ADMIN"); }
    public void animal(CurrentUser user,String animal,String permission) {
        if(user==null||!user.has(permission)) throw denied();if(administrator(user)) return;
        int count=jdbc.queryForObject("SELECT COUNT(*) FROM staff_assignments sa JOIN staff_profiles s ON s.id=sa.staff_id JOIN users u ON u.id=s.user_id WHERE s.user_id=? AND s.active=TRUE AND u.status='ACTIVE' AND sa.ends_at IS NULL AND sa.starts_at<=UTC_TIMESTAMP(6) AND (sa.animal_id=? OR sa.enclosure_id IN (SELECT enclosure_id FROM animal_enclosure_history WHERE animal_id=? AND exited_at IS NULL))",Integer.class,user.id(),animal,animal);
        if(count==0) throw denied();
    }
    public String staffId(CurrentUser user) { return jdbc.queryForList("SELECT id FROM staff_profiles WHERE user_id=? AND active=TRUE",String.class,user.id()).stream().findFirst().orElseThrow(ResourceAccess::denied); }
    public static ApiException denied() { return new ApiException(403,"ACCESS_DENIED","This operation is outside your assigned permissions or resources"); }
}
