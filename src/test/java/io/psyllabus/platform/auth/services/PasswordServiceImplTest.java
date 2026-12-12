package io.psyllabus.platform.auth.services;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordServiceImplTest {

    private final PasswordServiceImpl service = new PasswordServiceImpl(new BCryptPasswordEncoder(4));

    @Test
    void emailAddressIsNotAStrongPassword() {
        // Previously any value containing '@' bypassed the policy, so a guardian could keep their email.
        assertThat(service.isPasswordStrong("john.odhiambo@gmail.com")).isFalse();
    }

    @Test
    void phoneNumberIsNotAStrongPassword() {
        assertThat(service.isPasswordStrong("0712000001")).isFalse();
    }

    @Test
    void passwordOver72BytesIsRejected() {
        assertThat(service.isPasswordStrong("A1" + "x".repeat(71))).isFalse();
    }

    @Test
    void normalStrongPasswordIsAccepted() {
        assertThat(service.isPasswordStrong("Sunrise2026!")).isTrue();
    }
}
