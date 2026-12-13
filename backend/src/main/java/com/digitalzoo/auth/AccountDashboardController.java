package com.digitalzoo.auth;

import com.digitalzoo.common.ApiException;
import com.digitalzoo.security.CurrentUser;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/dashboards")
public class AccountDashboardController {
    private final AuthService auth;private final com.digitalzoo.report.DashboardService dashboards;
    public AccountDashboardController(AuthService auth,com.digitalzoo.report.DashboardService dashboards) { this.auth=auth;this.dashboards=dashboards; }
    @GetMapping("/{role}") public Map<String,Object> dashboard(@PathVariable String role,@AuthenticationPrincipal CurrentUser user) {
        String requested=role.toUpperCase(Locale.ROOT);
        if(!Set.of("ADMIN","STAFF","VISITOR").contains(requested)) throw ApiException.notFound("Dashboard");
        if(!user.roles().contains(requested)) throw new ApiException(403,"ACCESS_DENIED","This dashboard is not assigned to your account");
        Map<String,Object> result=new LinkedHashMap<>();result.put("role",requested);result.put("profile",auth.me(user.id()));
        result.putAll(dashboards.data(requested,user));
        return result;
    }
}
