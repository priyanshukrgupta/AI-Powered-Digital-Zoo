package com.digitalzoo.discovery;

import com.digitalzoo.report.DashboardService;
import com.digitalzoo.security.CurrentUser;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class DashboardPrivacyTest {
    private JdbcTemplate database() {
        return mock(JdbcTemplate.class, invocation -> {
            if(invocation.getMethod().getName().equals("queryForObject")) return 0L;
            if(invocation.getMethod().getName().equals("query")) return List.of();
            return org.mockito.Answers.RETURNS_DEFAULTS.answer(invocation);
        });
    }
    @ParameterizedTest @ValueSource(strings={"VISITOR","STAFF"})
    void personalDashboardsDoNotQueryOrReturnAuditActivity(String role) {
        var sql=database();var service=new DashboardService(sql,"Asia/Kolkata");
        var actor=new CurrentUser("fixture","fixture@example.test","Fixture",Set.of(role),Set.of());
        assertThat(service.data(role,actor)).doesNotContainKey("activities");
        assertThat(mockingDetails(sql).getInvocations()).allSatisfy(invocation->assertThat((String)invocation.getArgument(0)).doesNotContain("activity_logs"));
    }
    @Test void authorizedAdminRetainsAuditActivity() {
        var sql=database();var service=new DashboardService(sql,"Asia/Kolkata");
        var actor=new CurrentUser("fixture","fixture@example.test","Fixture",Set.of("ADMIN"),Set.of("audit.read"));
        assertThat(service.data("ADMIN",actor)).containsKey("activities");
        assertThat(mockingDetails(sql).getInvocations()).anySatisfy(invocation->assertThat((String)invocation.getArgument(0)).contains("activity_logs"));
    }
    @Test void adminWithoutAuditPermissionDoesNotReceiveAuditActivity() {
        var sql=database();var service=new DashboardService(sql,"Asia/Kolkata");
        var actor=new CurrentUser("fixture","fixture@example.test","Fixture",Set.of("ADMIN"),Set.of());
        assertThat(service.data("ADMIN",actor)).doesNotContainKey("activities");
        verifyNoInteractions(sql);
    }
}
