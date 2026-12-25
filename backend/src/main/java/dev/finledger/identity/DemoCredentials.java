package dev.finledger.identity;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Profile({"local", "demo"})
public class DemoCredentials implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwords;
    private final String secret;
    public DemoCredentials(JdbcTemplate jdbc, PasswordEncoder passwords, @Value("${DEMO_PASSWORD:}") String secret) {
        this.jdbc=jdbc; this.passwords=passwords; this.secret=secret;
    }
    @Override public void run(ApplicationArguments args) {
        if (secret.isBlank()) return;
        if (secret.length()<16 || secret.length()>72) throw new IllegalArgumentException("Demo password must contain 16 to 72 characters");
        if (jdbc.queryForObject("SELECT count(*) FROM users WHERE password_hash='!UNSET'", Integer.class)>0) {
            jdbc.update("UPDATE users SET password_hash=? WHERE password_hash='!UNSET'", passwords.encode(secret));
        }
    }
}
