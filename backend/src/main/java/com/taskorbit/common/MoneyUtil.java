package com.taskorbit.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.util.Locale;

public final class MoneyUtil {
    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ALPHANUM = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private MoneyUtil() {}

    public static BigDecimal round(BigDecimal value) {
        if (value == null) return ZERO;
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal percent(BigDecimal base, BigDecimal ratePercent) {
        if (base == null || ratePercent == null) return ZERO;
        return base.multiply(ratePercent).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    public static String randomCode(String prefix, int length) {
        StringBuilder sb = new StringBuilder(prefix).append('-');
        for (int i = 0; i < length; i++) {
            sb.append(ALPHANUM.charAt(RANDOM.nextInt(ALPHANUM.length())));
        }
        return sb.toString();
    }

    public static String slugify(String input) {
        if (input == null) return "workspace";
        String base = input.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (base.isBlank()) base = "workspace";
        return base.length() > 60 ? base.substring(0, 60) : base;
    }

    public static String formatInr(BigDecimal amount) {
        return "Rs. " + round(amount).toPlainString();
    }
}
