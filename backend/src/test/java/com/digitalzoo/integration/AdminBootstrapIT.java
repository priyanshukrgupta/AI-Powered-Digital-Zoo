package com.digitalzoo.integration;

import com.digitalzoo.common.ApiException;
import com.digitalzoo.user.UserAdministration;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.*;

/** Entire fixture, including temporary test-schema role membership changes, rolls back.
 * No account is deleted and no production connection can pass the initializer. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration") @ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
@Transactional
class AdminBootstrapIT {
    @Autowired UserAdministration admin;@Autowired JdbcTemplate jdbc;
    @BeforeEach void isolateAdminMembershipsWithinRollbackOnlyTransaction() {
        assertThat(jdbc.queryForObject("SELECT DATABASE()",String.class)).isEqualTo("digital_zoo_test");
        jdbc.queryForObject("SELECT id FROM roles WHERE code='ADMIN' FOR UPDATE",String.class);
        jdbc.update("DELETE ur FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE r.code='ADMIN'");
    }
    @Test void firstAdminBootstrapWorksOnceAndCannotBeReusedEvenIfAdminIsInactive() {
        String email="first-admin-"+UUID.randomUUID()+"@example.test";
        var first=admin.bootstrap(email,"First Admin Fixture","Bootstrap-fixture-only-2026!");
        assertThat(first.status()).isEqualTo("ACTIVE");assertThat(first.roles()).containsExactly("ADMIN");
        assertThat(first.permissions()).contains("user.manage");
        assertThat(jdbc.queryForObject("SELECT password_hash FROM users WHERE id=?",String.class,first.id())).startsWith("$2").doesNotContain("Bootstrap-fixture");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM activity_logs WHERE entity_id=? AND action='FIRST_ADMIN_INITIALIZED'",Integer.class,first.id())).isEqualTo(1);
        jdbc.update("UPDATE users SET status='INACTIVE' WHERE id=?",first.id());
        String duplicate="blocked-admin-"+UUID.randomUUID()+"@example.test";
        assertThatThrownBy(()->admin.bootstrap(duplicate,"Blocked Admin Fixture","Bootstrap-fixture-only-2026!"))
                .isInstanceOf(ApiException.class).hasMessageContaining("administrator already exists");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE email_normalized=?",Integer.class,duplicate)).isZero();
    }
    @Test void pendingSecondAdminDoesNotWeakenLastActiveAdminProtection() {
        var first=admin.bootstrap("last-admin-"+UUID.randomUUID()+"@example.test","Last Active Fixture","Bootstrap-fixture-only-2026!");
        var pending=admin.administrator(first.id(),new com.digitalzoo.user.UserController.AdminRequest("pending-admin-"+UUID.randomUUID()+"@example.test","Pending Admin Fixture"));
        assertThat(pending.status()).isEqualTo("PENDING_ACTIVATION");
        assertThatThrownBy(()->admin.status(first.id(),first.id(),"INACTIVE")).isInstanceOf(ApiException.class).hasMessageContaining("last active administrator");
        assertThatThrownBy(()->admin.grants(first.id(),first.id(),Set.of("VISITOR"),null)).isInstanceOf(ApiException.class).hasMessageContaining("last active administrator");
        assertThat(jdbc.queryForObject("SELECT status FROM users WHERE id=?",String.class,first.id())).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE ur.user_id=? AND r.code='ADMIN'",Integer.class,first.id())).isEqualTo(1);
        String role=jdbc.queryForObject("SELECT id FROM roles WHERE code='ADMIN'",String.class);
        assertThatThrownBy(()->admin.rolePermissions(first.id(),role,Set.of("audit.read"))).isInstanceOf(ApiException.class).hasMessageContaining("account-management authority");
    }
}
