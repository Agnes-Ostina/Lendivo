package lk.lendivo.shop.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OperatingHoursValidatorTests {

    @Test
    void acceptsValidOperatingHoursFormats() {
        assertThat(OperatingHoursValidator.isValid("Mon-Sat 08:30-18:00")).isTrue();
        assertThat(OperatingHoursValidator.isValid("Daily 9:00 AM - 6:00 PM")).isTrue();
        assertThat(OperatingHoursValidator.isValid("Mon-Fri 09:00-17:00, Sat 09:00-13:00")).isTrue();
        assertThat(OperatingHoursValidator.isValid("24/7")).isTrue();
    }

    @Test
    void rejectsInvalidOrMalformedOperatingHours() {
        assertThat(OperatingHoursValidator.isValid(null)).isFalse();
        assertThat(OperatingHoursValidator.isValid("   ")).isFalse();
        assertThat(OperatingHoursValidator.isValid("open sometimes")).isFalse();
        assertThat(OperatingHoursValidator.isValid("25:99-30:00")).isFalse();
        assertThat(OperatingHoursValidator.isValid("Mon-Fri 09:00-09:00")).isFalse();
        assertThat(OperatingHoursValidator.isValid("13:00 PM - 5:00 PM")).isFalse();
    }
}
