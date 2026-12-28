package com.taskorbit;

import com.taskorbit.modules.payment.PaymentService;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

class PaymentVerificationTest {

    @Test
    void verifiesValidHmacSha256RazorpaySignature() throws Exception {
        String secret = "test_secret_key_12345";
        String payload = "order_ABC123|pay_XYZ789";

        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String validSig = HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));

        assertTrue(PaymentService.verifyHmacSha256(payload, validSig, secret));
        assertFalse(PaymentService.verifyHmacSha256(payload, "tampered_sig", secret));
        assertFalse(PaymentService.verifyHmacSha256("order_OTHER|pay_XYZ789", validSig, secret));
        assertFalse(PaymentService.verifyHmacSha256(payload, validSig, "wrong_secret"));
    }
}
