package dev.finledger.common;

import static org.assertj.core.api.Assertions.*;
import java.nio.file.*;
import org.junit.jupiter.api.Test;

class ArchitectureTest {
    @Test void onlyLedgerModuleWritesPostingsAndBalanceProjections() throws Exception {
        try(var files=Files.walk(Path.of("src/main/java"))) {
            for(var path:files.filter(p->p.toString().endsWith(".java")).toList()) {
                String source=Files.readString(path).toLowerCase();
                if(source.matches("(?s).*(insert into (entries|journal_batches)|update accounts set balance).*"))
                    assertThat(path.toString().replace('\\','/')).contains("/ledger/");
            }
        }
    }
}
