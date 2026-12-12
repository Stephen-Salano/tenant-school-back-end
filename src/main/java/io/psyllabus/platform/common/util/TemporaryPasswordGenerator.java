package io.psyllabus.platform.common.util;

import lombok.experimental.UtilityClass;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Generates first-login passwords for accounts the platform creates on someone's behalf
 * (school admins, staff, students, guardians).
 *
 * <p>Output is always {@value #LENGTH} ASCII characters (well under BCrypt's 72-byte limit)
 * and always contains an uppercase letter, a lowercase letter, a digit and a symbol, so it
 * passes {@code PasswordService.isPasswordStrong}. Look-alike characters (0/O, 1/l/I) are
 * excluded because these passwords are often read aloud or copied by hand.
 */
@UtilityClass
public class TemporaryPasswordGenerator {

    public static final int LENGTH = 16;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijkmnopqrstuvwxyz";
    private static final String DIGITS = "23456789";
    private static final String SYMBOLS = "@#$%&*!?";
    private static final String ALL = UPPER + LOWER + DIGITS + SYMBOLS;

    public static String generate() {
        List<Character> chars = new ArrayList<>(LENGTH);
        chars.add(pick(UPPER));
        chars.add(pick(LOWER));
        chars.add(pick(DIGITS));
        chars.add(pick(SYMBOLS));
        while (chars.size() < LENGTH) {
            chars.add(pick(ALL));
        }
        Collections.shuffle(chars, RANDOM);

        StringBuilder sb = new StringBuilder(LENGTH);
        chars.forEach(sb::append);
        return sb.toString();
    }

    private static char pick(String alphabet) {
        return alphabet.charAt(RANDOM.nextInt(alphabet.length()));
    }
}
