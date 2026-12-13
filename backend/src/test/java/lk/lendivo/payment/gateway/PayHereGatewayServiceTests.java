package lk.lendivo.payment.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import lk.lendivo.payment.config.PaymentProperties;
import lk.lendivo.payment.exception.PaymentGatewayConfigurationException;
import org.junit.jupiter.api.Test;

class PayHereGatewayServiceTests {

    private static final String TEST_MERCHANT_ID = "1229999";
    private static final String TEST_MERCHANT_SECRET = "TestSandboxSecret_NotReal_12345";

    private PayHereGatewayService createConfiguredService() {
        PaymentProperties props = new PaymentProperties();
        props.setDefaultCurrency("LKR");
        props.getPayhere().setSandbox(true);
        props.getPayhere().setMerchantId(TEST_MERCHANT_ID);
        props.getPayhere().setMerchantSecret(TEST_MERCHANT_SECRET);
        props.getPayhere().setCheckoutUrl("https://sandbox.payhere.lk/pay/checkout");
        props.getPayhere().setNotifyUrl("http://localhost:8080/api/payments/payhere/notify");
        props.getPayhere().setReturnUrl("http://localhost:5173/payments/return");
        props.getPayhere().setCancelUrl("http://localhost:5173/payments/cancel");
        return new PayHereGatewayService(props);
    }

    @Test
    void generatesOfficialPayHereCheckoutHashAndFormatsAmountWithTwoDecimals() throws Exception {
        PayHereGatewayService service = createConfiguredService();

        String hash = service.generateCheckoutHash("PAY-20261213-ABCD1234", new BigDecimal("2500.5"), "LKR");

        String secretHash = md5Upper(TEST_MERCHANT_SECRET);
        String expected = md5Upper(TEST_MERCHANT_ID + "PAY-20261213-ABCD1234" + "2500.50" + "LKR" + secretHash);

        assertThat(hash).isEqualTo(expected);
        assertThat(service.formatPayHereAmount(new BigDecimal("1000"))).isEqualTo("1000.00");
    }

    @Test
    void verifiesOfficialPayHereNotificationSignatureAndRejectsTampering() throws Exception {
        PayHereGatewayService service = createConfiguredService();
        String secretHash = md5Upper(TEST_MERCHANT_SECRET);
        String validSig = md5Upper(TEST_MERCHANT_ID + "PAY-001" + "1500.00" + "LKR" + "2" + secretHash);

        assertThat(service.verifyNotificationSignature(
                TEST_MERCHANT_ID, "PAY-001", "1500.00", "LKR", "2", validSig
        )).isTrue();

        // Tampered amount, status code, currency, or signature must fail verification
        assertThat(service.verifyNotificationSignature(
                TEST_MERCHANT_ID, "PAY-001", "100.00", "LKR", "2", validSig
        )).isFalse();
        assertThat(service.verifyNotificationSignature(
                TEST_MERCHANT_ID, "PAY-001", "1500.00", "LKR", "-2", validSig
        )).isFalse();
        assertThat(service.verifyNotificationSignature(
                TEST_MERCHANT_ID, "PAY-001", "1500.00", "USD", "2", validSig
        )).isFalse();
        assertThat(service.verifyNotificationSignature(
                TEST_MERCHANT_ID, "PAY-001", "1500.00", "LKR", "2", "INVALID_SIGNATURE"
        )).isFalse();
    }

    @Test
    void rejectsLiveModeNonSandboxUrlAndMissingMerchantCredentials() {
        PaymentProperties nonSandbox = new PaymentProperties();
        nonSandbox.getPayhere().setSandbox(false);
        nonSandbox.getPayhere().setMerchantId(TEST_MERCHANT_ID);
        nonSandbox.getPayhere().setMerchantSecret(TEST_MERCHANT_SECRET);
        PayHereGatewayService liveService = new PayHereGatewayService(nonSandbox);

        assertThatThrownBy(() -> liveService.generateCheckoutHash("ORD-1", new BigDecimal("100.00"), "LKR"))
                .isInstanceOf(PaymentGatewayConfigurationException.class)
                .hasMessageContaining("Sandbox");

        PaymentProperties liveUrl = new PaymentProperties();
        liveUrl.getPayhere().setSandbox(true);
        liveUrl.getPayhere().setMerchantId(TEST_MERCHANT_ID);
        liveUrl.getPayhere().setMerchantSecret(TEST_MERCHANT_SECRET);
        liveUrl.getPayhere().setCheckoutUrl("https://www.payhere.lk/pay/checkout");
        PayHereGatewayService badUrlService = new PayHereGatewayService(liveUrl);

        assertThatThrownBy(() -> badUrlService.generateCheckoutHash("ORD-1", new BigDecimal("100.00"), "LKR"))
                .isInstanceOf(PaymentGatewayConfigurationException.class)
                .hasMessageContaining("sandbox.payhere.lk");

        PaymentProperties missingCreds = new PaymentProperties();
        missingCreds.getPayhere().setSandbox(true);
        PayHereGatewayService missingService = new PayHereGatewayService(missingCreds);

        assertThatThrownBy(() -> missingService.generateCheckoutHash("ORD-1", new BigDecimal("100.00"), "LKR"))
                .isInstanceOf(PaymentGatewayConfigurationException.class)
                .hasMessageContaining("not configured");
    }

    @Test
    void computesDeterministicNonSecretFingerprintForDuplicateDetection() {
        PayHereGatewayService service = createConfiguredService();
        String fp1 = service.computeCallbackFingerprint(TEST_MERCHANT_ID, "ORD-1", "32001", "1500.00", "LKR", "2");
        String fp2 = service.computeCallbackFingerprint(TEST_MERCHANT_ID, "ORD-1", "32001", "1500.00", "LKR", "2");
        String fp3 = service.computeCallbackFingerprint(TEST_MERCHANT_ID, "ORD-1", "32001", "1500.00", "LKR", "-2");

        assertThat(fp1).hasSize(64).isEqualTo(fp2).isNotEqualTo(fp3);
    }

    private static String md5Upper(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        return HexFormat.of().withUpperCase().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
    }
}
