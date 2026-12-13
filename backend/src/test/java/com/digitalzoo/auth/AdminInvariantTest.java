package com.digitalzoo.auth;

import com.digitalzoo.audit.AuditService;
import com.digitalzoo.common.ApiException;
import com.digitalzoo.user.UserAdministration;
import com.digitalzoo.user.persistence.jpa.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

class AdminInvariantTest {
    @Test void lastAdministratorCannotBeDeactivatedAndSessionsAreNotRevoked() {
        var users=mock(UserRepository.class);var roles=mock(RoleRepository.class);var jdbc=mock(JdbcTemplate.class);var sessions=mock(SessionStore.class);
        var user=new UserEntity();user.status="ACTIVE";var role=new RoleEntity();role.code="ADMIN";user.roles.add(role);
        when(users.lockById(user.id)).thenReturn(Optional.of(user));
        when(jdbc.queryForObject(anyString(),eq(Integer.class))).thenReturn(1);
        var service=new UserAdministration(users,roles,mock(PermissionRepository.class),mock(AuthService.class),mock(PasswordEncoder.class),sessions,mock(AuditService.class),jdbc);
        assertThatThrownBy(()->service.status("actor",user.id,"INACTIVE")).isInstanceOf(ApiException.class).hasMessageContaining("last active administrator");
        verify(roles).lockAdministration();verifyNoInteractions(sessions);assertThat(user.status).isEqualTo("ACTIVE");
    }
}
