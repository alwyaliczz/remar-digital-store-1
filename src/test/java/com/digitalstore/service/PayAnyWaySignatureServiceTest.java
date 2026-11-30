
package com.digitalstore.service;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PayAnyWaySignatureServiceTest {

    private final PayAnyWaySignatureService service =
            new PayAnyWaySignatureService("QWERTY");

    @Test
    void acceptsValidCheckSignature() {

        Map<String, String> params = new HashMap<>();

        params.put("MNT_COMMAND", "CHECK");
        params.put("MNT_ID", "54600817");
        params.put("MNT_TRANSACTION_ID", "FF790ABCD");
        params.put("MNT_AMOUNT", "120.25");
        params.put("MNT_CURRENCY_CODE", "RUB");
        params.put("MNT_TEST_MODE", "0");
        params.put(
                "MNT_SIGNATURE",
                "ea2d49048bdf11857f1b50270aedbc8d"
        );

        assertThat(
                service.verifyCheckSignature(params)
        ).isTrue();
    }

    @Test
    void rejectsInvalidSignature() {

        Map<String, String> params = new HashMap<>();

        params.put("MNT_COMMAND", "CHECK");
        params.put("MNT_ID", "54600817");
        params.put("MNT_TRANSACTION_ID", "FF790ABCD");
        params.put("MNT_AMOUNT", "120.25");
        params.put("MNT_CURRENCY_CODE", "RUB");
        params.put("MNT_TEST_MODE", "0");
        params.put(
                "MNT_SIGNATURE",
                "00000000000000000000000000000000"
        );

        assertThat(
                service.verifyCheckSignature(params)
        ).isFalse();
    }

    @Test
    void generatesCorrectResponseSignature() {

        String signature =
                service.generateResponseSignature(
                        "402",
                        "54600817",
                        "FF790ABCD"
                );

        assertThat(signature).isEqualTo(
                "5ebb58862cf8781b62bcc2cc8d66913e"
        );
    }
}
