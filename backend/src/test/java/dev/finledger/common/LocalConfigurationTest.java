package dev.finledger.common;

import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.Test;

class LocalConfigurationTest {
    @Test void onlyLocalPostgresAddressesAreAccepted() {
        for (String host : new String[]{"localhost", "127.0.0.1", "db", "[::1]"}) {
            assertThatCode(() -> LocalConfiguration.requireLocalDatabase("jdbc:postgresql://" + host + ":5432/finledger"))
                .doesNotThrowAnyException();
        }
        for (String url : new String[]{"jdbc:h2:mem:test", "jdbc:postgresql://db.example.com/f", "jdbc:postgresql://localhost.evil/f",
                "jdbc:postgresql://user@localhost/f", "jdbc:postgresql://localhost/f?socketFactory=remote"}) {
            assertThatThrownBy(() -> LocalConfiguration.requireLocalDatabase(url)).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
