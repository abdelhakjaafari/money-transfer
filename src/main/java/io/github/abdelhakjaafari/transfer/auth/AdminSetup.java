package io.github.abdelhakjaafari.transfer.auth;

import io.github.abdelhakjaafari.transfer.auth.User.Role;
import io.github.abdelhakjaafari.transfer.common.AppProperties;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** Creates the administrator given by ADMIN_EMAIL and ADMIN_PASSWORD, if there is one. */
@Component
class AdminSetup implements ApplicationRunner {

    private final AuthService auth;
    private final AppProperties properties;

    AdminSetup(AuthService auth, AppProperties properties) {
        this.auth = auth;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (StringUtils.hasText(properties.adminEmail()) && StringUtils.hasText(properties.adminPassword())
                && !auth.exists(properties.adminEmail())) {
            auth.register(properties.adminEmail(), properties.adminPassword(), Role.ADMIN);
        }
    }
}
