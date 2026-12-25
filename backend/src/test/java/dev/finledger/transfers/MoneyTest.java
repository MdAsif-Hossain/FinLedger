package dev.finledger.transfers;

import static org.assertj.core.api.Assertions.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MoneyTest {
    @Test void validatesCanonicalExactMoney() {
        UUID from=UUID.randomUUID(),to=UUID.randomUUID();
        for(String invalid:new String[]{"0.00","-1.00","75","75.000"," 75.00","7.5e1","+75.00","075.00","10000.01"}) {
            assertThatThrownBy(()->TransferService.validate(new TransferService.Draft(from,to,invalid,"EUR"))).isInstanceOf(dev.finledger.common.ApiException.class);
        }
        assertThat(TransferService.validate(new TransferService.Draft(from,to,"75.00","EUR")).toPlainString()).isEqualTo("75.00");
    }
}
