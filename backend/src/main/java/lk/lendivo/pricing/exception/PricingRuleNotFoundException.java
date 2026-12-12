package lk.lendivo.pricing.exception;

public class PricingRuleNotFoundException extends RuntimeException {

    public PricingRuleNotFoundException() {
        super("Pricing rule not found.");
    }
}
