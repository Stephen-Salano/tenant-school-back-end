package io.psyllabus.platform.common.util;

import io.psyllabus.platform.auth.services.PasswordServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TemporaryPasswordGeneratorTest {

    @Test
    void everyPasswordPassesPolicyAndFitsBcrypt() {
        PasswordServiceImpl policy = new PasswordServiceImpl(new BCryptPasswordEncoder(4));
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 10_000; i++) {
            String p = TemporaryPasswordGenerator.generate();
            assertThat(p).hasSize(TemporaryPasswordGenerator.LENGTH);
            assertThat(p.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(72);
            assertThat(policy.isPasswordStrong(p)).as(p).isTrue();
            assertThat(p.chars().anyMatch(Character::isLowerCase)).isTrue();
            assertThat(p.chars().anyMatch(c -> "@#$%&*!?".indexOf(c) >= 0)).isTrue();
            seen.add(p);
        }
        assertThat(seen).hasSize(10_000);
    }
}
