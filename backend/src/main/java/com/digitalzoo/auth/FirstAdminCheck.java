package com.digitalzoo.auth;

import javax.sql.DataSource;
import java.util.Map;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;

/** Launcher-only entry point. No component scan, migrations, JPA, web server or workers.
 * Boot loads the same application configuration/profiles as the bootstrap process. */
@ImportAutoConfiguration(DataSourceAutoConfiguration.class)
public class FirstAdminCheck {
    public static final int NONE=0, EXISTS=10, FAILED=20;

    public static int inspect(DataSource source) {
        try(var connection=source.getConnection()) {
            connection.setReadOnly(true);
            connection.setAutoCommit(false);
            try(var statement=connection.prepareStatement("SELECT COUNT(*) FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE r.code='ADMIN'")) {
                statement.setQueryTimeout(5);
                try(var result=statement.executeQuery()) {
                    if(!result.next()) return FAILED;
                    return result.getLong(1)>0?EXISTS:NONE;
                }
            } finally { connection.rollback(); }
        } catch(Exception failure) {
            // Never print datasource credentials, account details or driver errors.
            return FAILED;
        }
    }

    public static void main(String[] args) {
        int outcome=FAILED;
        var application=new SpringApplication(FirstAdminCheck.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setBannerMode(Banner.Mode.OFF);
        application.setLogStartupInfo(false);
        application.setDefaultProperties(Map.of("logging.level.root","OFF"));
        try(var context=application.run(args)) {
            outcome=inspect(context.getBean(DataSource.class));
        } catch(Exception failure) { outcome=FAILED; }
        System.out.println("FIRST_ADMIN_CHECK:"+switch(outcome) { case NONE->"NONE";case EXISTS->"EXISTS";default->"FAILED"; });
        System.exit(outcome);
    }
}
