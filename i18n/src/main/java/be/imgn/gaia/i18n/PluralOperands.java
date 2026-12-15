package be.imgn.gaia.i18n;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;

/**
 * The operands of the plural rules of CLDR, taken from a number as it is displayed: 1.50 has one integer digit and two
 * fraction digits, one of them without the trailing zero.
 *
 * @param i the integer digits; of a number too large for a {@code long}, a number with the same last 18 digits
 * @param v the number of fraction digits, with trailing zeros
 * @param w the number of fraction digits, without trailing zeros
 * @param f the fraction digits, with trailing zeros, as an integer
 * @param t the fraction digits, without trailing zeros, as an integer
 */
record PluralOperands(long i, int v, int w, long f, long t) {

    // Fraction digits beyond these cannot fit a long: no rule looks that far.
    private static final int MAX_DIGITS = 18;
    // The rules compare the integer digits with small numbers and take them modulo powers of ten up to a million,
    // which the last 18 digits of a large number answer as the number itself does, once kept large.
    private static final BigInteger LIMIT = BigInteger.TEN.pow(MAX_DIGITS);
    private static final int TEN = 10;

    static PluralOperands of(long number) {
        // Math.abs(Long.MIN_VALUE) is negative.
        var i = number == Long.MIN_VALUE ? integerDigits(BigInteger.valueOf(number)) : Math.abs(number);
        return new PluralOperands(i, 0, 0, 0, 0);
    }

    static PluralOperands of(BigDecimal number) {
        var absolute = number.abs();
        if (absolute.scale() > MAX_DIGITS) {
            absolute = absolute.setScale(MAX_DIGITS, RoundingMode.DOWN);
        }
        var v = Math.max(absolute.scale(), 0);
        var integer = absolute.toBigInteger();
        var i = integerDigits(integer);
        if (v == 0) {
            return new PluralOperands(i, 0, 0, 0, 0);
        }
        var f = absolute.subtract(new BigDecimal(integer)).unscaledValue().longValueExact();
        var w = v;
        var t = f;
        while (t != 0 && t % TEN == 0) {
            t /= TEN;
            w--;
        }
        return new PluralOperands(i, v, t == 0 ? 0 : w, f, t);
    }

    private static long integerDigits(BigInteger integer) {
        var absolute = integer.abs();
        return absolute.compareTo(LIMIT) < 0
                ? absolute.longValueExact()
                : absolute.mod(LIMIT).add(LIMIT).longValueExact();
    }
}
