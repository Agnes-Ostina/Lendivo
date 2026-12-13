package lk.lendivo.payment.gateway;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.HexFormat;
import java.util.Locale;
import lk.lendivo.identity.domain.User;
import lk.lendivo.payment.config.PaymentProperties;
import lk.lendivo.payment.domain.PaymentTransaction;
import lk.lendivo.payment.exception.PaymentGatewayConfigurationException;
import lk.lendivo.payment.web.dto.PayHereCheckoutDataResponse;
import lk.lendivo.reservation.domain.Reservation;
import org.springframework.stereotype.Service;

/**
 * Isolates official PayHere Sandbox Checkout integration and server-to-server notification
 * signature verification. Never exposes the merchant secret outside this service.
 */
@Service
public class PayHereGatewayService {

    private static final HexFormat UPPER_HEX = HexFormat.of().withUpperCase();
    private static final HexFormat LOWER_HEX = HexFormat.of();

    private final PaymentProperties paymentProperties;

    public PayHereGatewayService(PaymentProperties paymentProperties) {
        this.paymentProperties = paymentProperties;
    }

    public String getConfiguredMerchantId() {
        PaymentProperties.PayHereProperties cfg = requireConfiguredSandbox();
        return cfg.getMerchantId().trim();
    }

    public boolean isMerchantIdMatch(String incomingMerchantId) {
        if (incomingMerchantId == null || incomingMerchantId.isBlank()) {
            return false;
        }
        String configured = getConfiguredMerchantId();
        return MessageDigest.isEqual(
                configured.getBytes(StandardCharsets.UTF_8),
                incomingMerchantId.trim().getBytes(StandardCharsets.UTF_8)
        );
    }

    /**
     * Formats monetary values to PayHere's required two-decimal-place dot-separated string (e.g. "1000.00").
     */
    public String formatPayHereAmount(BigDecimal amount) {
        BigDecimal scaled = amount.setScale(2, RoundingMode.HALF_UP);
        DecimalFormat df = new DecimalFormat("0.00", DecimalFormatSymbols.getInstance(Locale.ROOT));
        df.setGroupingUsed(false);
        return df.format(scaled);
    }

    /**
     * Generates the official PayHere Checkout request hash:
     * UPPER(MD5(merchant_id + order_id + amount + currency + UPPER(MD5(merchant_secret))))
     */
    public String generateCheckoutHash(String orderId, BigDecimal amount, String currency) {
        PaymentProperties.PayHereProperties cfg = requireConfiguredSandbox();
        String merchantId = cfg.getMerchantId().trim();
        String secretHash = md5Upper(cfg.getMerchantSecret().trim());
        String formattedAmount = formatPayHereAmount(amount);
        String normalizedCurrency = currency.trim().toUpperCase(Locale.ROOT);
        return md5Upper(merchantId + orderId + formattedAmount + normalizedCurrency + secretHash);
    }

    /**
     * Verifies the official PayHere notify_url callback signature:
     * UPPER(MD5(merchant_id + order_id + payhere_amount + payhere_currency + status_code + UPPER(MD5(merchant_secret))))
     */
    public boolean verifyNotificationSignature(
            String merchantId,
            String orderId,
            String payhereAmount,
            String payhereCurrency,
            String statusCode,
            String receivedMd5Sig
    ) {
        if (merchantId == null || orderId == null || payhereAmount == null
                || payhereCurrency == null || statusCode == null || receivedMd5Sig == null
                || receivedMd5Sig.isBlank()) {
            return false;
        }
        PaymentProperties.PayHereProperties cfg = requireConfiguredSandbox();
        String secretHash = md5Upper(cfg.getMerchantSecret().trim());
        String expected = md5Upper(
                merchantId.trim()
                        + orderId.trim()
                        + payhereAmount.trim()
                        + payhereCurrency.trim()
                        + statusCode.trim()
                        + secretHash
        );
        String actual = receivedMd5Sig.trim().toUpperCase(Locale.ROOT);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8)
        );
    }

    /**
     * Builds the non-secret PayHere Checkout form submission payload returned to the React frontend.
     */
    public PayHereCheckoutDataResponse buildCheckoutPayload(
            PaymentTransaction transaction,
            Reservation reservation,
            User customer,
            String itemsSummary
    ) {
        PaymentProperties.PayHereProperties cfg = requireConfiguredSandbox();
        String formattedAmount = formatPayHereAmount(transaction.getAmount());
        String hash = generateCheckoutHash(
                transaction.getInternalReference(),
                transaction.getAmount(),
                transaction.getCurrency()
        );

        String[] names = splitFullName(customer.getFullName());
        String phone = (customer.getPhoneNumber() != null && !customer.getPhoneNumber().isBlank())
                ? customer.getPhoneNumber().trim()
                : "0770000000";
        String city = reservation.getProviderProfile() != null
                && reservation.getProviderProfile().getCity() != null
                && !reservation.getProviderProfile().getCity().isBlank()
                ? reservation.getProviderProfile().getCity().trim()
                : "Colombo";
        String address = reservation.getProviderProfile() != null
                && reservation.getProviderProfile().getAddressLine() != null
                && !reservation.getProviderProfile().getAddressLine().isBlank()
                ? reservation.getProviderProfile().getAddressLine().trim()
                : "Colombo, Sri Lanka";

        String returnUrl = appendQueryParam(cfg.getReturnUrl(), "paymentId", transaction.getId().toString());
        returnUrl = appendQueryParam(returnUrl, "reservationId", reservation.getId().toString());
        String cancelUrl = appendQueryParam(cfg.getCancelUrl(), "paymentId", transaction.getId().toString());
        cancelUrl = appendQueryParam(cancelUrl, "reservationId", reservation.getId().toString());

        return new PayHereCheckoutDataResponse(
                cfg.getCheckoutUrl().trim(),
                cfg.isSandbox(),
                cfg.getMerchantId().trim(),
                returnUrl,
                cancelUrl,
                cfg.getNotifyUrl().trim(),
                transaction.getInternalReference(),
                itemsSummary,
                transaction.getCurrency(),
                formattedAmount,
                names[0],
                names[1],
                customer.getEmail(),
                phone,
                address,
                city,
                "Sri Lanka",
                hash,
                reservation.getId().toString(),
                transaction.getPaymentPurpose().name()
        );
    }

    /**
     * Computes a deterministic non-secret SHA-256 fingerprint for callback duplicate detection.
     */
    public String computeCallbackFingerprint(
            String merchantId,
            String orderId,
            String paymentId,
            String payhereAmount,
            String payhereCurrency,
            String statusCode
    ) {
        String canonical = String.join("|",
                safe(merchantId),
                safe(orderId),
                safe(paymentId),
                safe(payhereAmount),
                safe(payhereCurrency),
                safe(statusCode)
        );
        return sha256Lower(canonical);
    }

    private PaymentProperties.PayHereProperties requireConfiguredSandbox() {
        PaymentProperties.PayHereProperties cfg = paymentProperties.getPayhere();
        if (cfg == null) {
            throw new PaymentGatewayConfigurationException("PayHere payment configuration is missing.");
        }
        if (!cfg.isSandbox()) {
            throw new PaymentGatewayConfigurationException(
                    "PayHere live mode is disabled; only PayHere Sandbox mode is permitted.");
        }
        if (cfg.getCheckoutUrl() == null || !cfg.getCheckoutUrl().toLowerCase(Locale.ROOT).contains("sandbox.payhere.lk")) {
            throw new PaymentGatewayConfigurationException(
                    "PayHere checkout URL must point to sandbox.payhere.lk.");
        }
        if (cfg.getMerchantId() == null || cfg.getMerchantId().isBlank()
                || cfg.getMerchantSecret() == null || cfg.getMerchantSecret().isBlank()) {
            throw new PaymentGatewayConfigurationException(
                    "PayHere Sandbox merchant credentials are not configured on the backend.");
        }
        return cfg;
    }

    private static String md5Upper(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            return UPPER_HEX.formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("MD5 algorithm unavailable", ex);
        }
    }

    private static String sha256Lower(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return LOWER_HEX.formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private static String[] splitFullName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return new String[]{"Lendivo", "Customer"};
        }
        String trimmed = fullName.trim();
        int space = trimmed.indexOf(' ');
        if (space < 0) {
            return new String[]{trimmed, "Customer"};
        }
        String first = trimmed.substring(0, space).trim();
        String last = trimmed.substring(space + 1).trim();
        return new String[]{first.isEmpty() ? "Lendivo" : first, last.isEmpty() ? "Customer" : last};
    }

    private static String appendQueryParam(String baseUrl, String key, String value) {
        String separator = baseUrl.contains("?") ? "&" : "?";
        return baseUrl + separator + key + "=" + value;
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }
}
