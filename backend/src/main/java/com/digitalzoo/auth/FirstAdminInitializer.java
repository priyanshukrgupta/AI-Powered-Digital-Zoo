package com.digitalzoo.auth;

import com.digitalzoo.user.UserAdministration;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component @Profile("bootstrap-admin")
public class FirstAdminInitializer implements ApplicationRunner {
    private final UserAdministration admin;private final Environment environment;private final ConfigurableApplicationContext context;
    public FirstAdminInitializer(UserAdministration admin,Environment environment,ConfigurableApplicationContext context) { this.admin=admin;this.environment=environment;this.context=context; }
    @Override public void run(ApplicationArguments arguments) {
        try {
            admin.bootstrap(environment.getRequiredProperty("ZOO_BOOTSTRAP_ADMIN_EMAIL"),environment.getRequiredProperty("ZOO_BOOTSTRAP_ADMIN_NAME"),environment.getRequiredProperty("ZOO_BOOTSTRAP_ADMIN_PASSWORD"));
            System.out.println("First administrator created. No credentials were printed.");
        } finally { context.close(); }
    }
}
