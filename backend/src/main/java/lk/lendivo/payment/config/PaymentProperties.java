package lk.lendivo.payment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "lendivo.payment")
public class PaymentProperties {

    private String defaultCurrency = "LKR";
    private PayHereProperties payhere = new PayHereProperties();

    public String getDefaultCurrency() {
        return defaultCurrency;
    }

    public void setDefaultCurrency(String defaultCurrency) {
        this.defaultCurrency = defaultCurrency;
    }

    public PayHereProperties getPayhere() {
        return payhere;
    }

    public void setPayhere(PayHereProperties payhere) {
        this.payhere = payhere;
    }

    public static class PayHereProperties {

        private boolean sandbox = true;
        private String merchantId = "";
        private String merchantSecret = "";
        private String checkoutUrl = "https://sandbox.payhere.lk/pay/checkout";
        private String notifyUrl = "http://localhost:8080/api/payments/payhere/notify";
        private String returnUrl = "http://localhost:5173/payments/return";
        private String cancelUrl = "http://localhost:5173/payments/cancel";

        public boolean isSandbox() {
            return sandbox;
        }

        public void setSandbox(boolean sandbox) {
            this.sandbox = sandbox;
        }

        public String getMerchantId() {
            return merchantId;
        }

        public void setMerchantId(String merchantId) {
            this.merchantId = merchantId;
        }

        public String getMerchantSecret() {
            return merchantSecret;
        }

        public void setMerchantSecret(String merchantSecret) {
            this.merchantSecret = merchantSecret;
        }

        public String getCheckoutUrl() {
            return checkoutUrl;
        }

        public void setCheckoutUrl(String checkoutUrl) {
            this.checkoutUrl = checkoutUrl;
        }

        public String getNotifyUrl() {
            return notifyUrl;
        }

        public void setNotifyUrl(String notifyUrl) {
            this.notifyUrl = notifyUrl;
        }

        public String getReturnUrl() {
            return returnUrl;
        }

        public void setReturnUrl(String returnUrl) {
            this.returnUrl = returnUrl;
        }

        public String getCancelUrl() {
            return cancelUrl;
        }

        public void setCancelUrl(String cancelUrl) {
            this.cancelUrl = cancelUrl;
        }
    }
}
