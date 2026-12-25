package dev.finledger.common;

import java.net.URI;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** Prevent accidental cloud dependency in the zero-cost local/demo profiles. */
@Configuration
@Profile({"local", "demo"})
public class LocalConfiguration {
    public LocalConfiguration(@Value("${spring.datasource.url}") String databaseUrl) {
        requireLocalDatabase(databaseUrl);
    }

    static void requireLocalDatabase(String databaseUrl) {
        if (!databaseUrl.startsWith("jdbc:postgresql://")) {
            throw new IllegalArgumentException("Local profile requires PostgreSQL on a local address");
        }
        URI uri = URI.create(databaseUrl.substring(5));
        if (!Set.of("localhost", "127.0.0.1", "[::1]", "db").contains(uri.getHost())
                || uri.getRawUserInfo() != null || uri.getRawQuery() != null) {
            throw new IllegalArgumentException("Local profile forbids external database addresses and URL credentials/options");
        }
    }
}
