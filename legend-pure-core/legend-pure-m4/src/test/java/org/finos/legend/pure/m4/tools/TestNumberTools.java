// Copyright 2026 Goldman Sachs
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//      http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package org.finos.legend.pure.m4.tools;

import org.finos.legend.pure.m4.coreinstance.primitive.FloatCoreInstance;
import org.junit.Assert;
import org.junit.Test;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Set;
import java.util.TreeSet;

public class TestNumberTools
{
    @Test
    public void testToCanonicalPureDecimal()
    {
        // scale of zero or more: no exponent
        assertCanonicalDecimal("0", "0", 0);
        assertCanonicalDecimal("0.00", "0", 2);
        assertCanonicalDecimal("1000", "1000", 0);
        assertCanonicalDecimal("7.50", "750", 2);
        assertCanonicalDecimal("-0.125", "-125", 3);
        assertCanonicalDecimal("0.0000000001", "1", 10);

        // negative scale: the unscaled value, E, and the negated scale
        assertCanonicalDecimal("0E5", "0", -5);
        assertCanonicalDecimal("1E3", "1", -3);
        assertCanonicalDecimal("10E2", "10", -2);
        assertCanonicalDecimal("-15E2", "-15", -2);
        assertCanonicalDecimal("12345678901234567890123E10", "12345678901234567890123", -10);
        assertCanonicalDecimal("1E2147483647", "1", -Integer.MAX_VALUE);
        assertCanonicalDecimal("1E2147483648", "1", Integer.MIN_VALUE);
    }

    @Test
    public void testCanonicalizePureFloat()
    {
        assertCanonicalFloat("0.0", "0");
        assertCanonicalFloat("0.0", "0.0");
        assertCanonicalFloat("0.0", "-0.000");
        assertCanonicalFloat("0.0", "0e5");
        assertCanonicalFloat("1.0", "1");
        assertCanonicalFloat("1.0", "1.0");
        assertCanonicalFloat("1.0", "1.000");
        assertCanonicalFloat("1000.0", "1000");
        assertCanonicalFloat("1000.0", "1e3");
        assertCanonicalFloat("1500.0", "1.50e3");
        assertCanonicalFloat("7.5", "7.5");
        assertCanonicalFloat("7.5", "7.500");
        assertCanonicalFloat("-7.05", "-7.0500");
        assertCanonicalFloat("100.001", "100.00100");
        assertCanonicalFloat("0.0000000001", "1e-10");
        assertCanonicalFloat("0.0000000001", "1.00e-10");
        assertCanonicalFloat("12345678901234567890.123", "12345678901234567890.1230");
    }

    @Test
    public void testParseDecimal()
    {
        assertParsesToDecimal("0", 0, "0");
        assertParsesToDecimal("0", 1, "-0.0");
        assertParsesToDecimal("1000", 0, "1000");
        assertParsesToDecimal("750", 2, "007.50");
        assertParsesToDecimal("5", 1, ".5");
        assertParsesToDecimal("-314159", 5, "-3.14159");
        assertParsesToDecimal("314159", 5, "+3.14159");
        assertParsesToDecimal("12345678901234567890123", 3, "12345678901234567890.123");
    }

    @Test
    public void testParseDecimalWithExponent()
    {
        assertParsesToDecimal("1", -3, "1e3");
        assertParsesToDecimal("1", -3, "1E3");
        assertParsesToDecimal("1", -3, "1E+3");
        assertParsesToDecimal("1", -3, "1E0003");
        assertParsesToDecimal("1", 3, "1E-3");
        assertParsesToDecimal("1", 0, "1E0");
        assertParsesToDecimal("1", 0, "1E-0");
        assertParsesToDecimal("15", -2, "1.5e3");
        assertParsesToDecimal("-150", -1, "-1.50e3");
        assertParsesToDecimal("150", 1, "1.50e1");
        assertParsesToDecimal("0", -5, "0e5");
        assertParsesToDecimal("5", 6, ".5e-5");
        assertParsesToDecimal("1", -2147483647, "1E2147483647");
        assertParsesToDecimal("1", 2147483647, "1E-2147483647");
        assertParsesToDecimal("15", 2147483647, "1.5E-2147483646");
    }

    @Test
    public void testParseDecimalWithExponentOutsideInt()
    {
        // the exponents are out of the range of an int, but the scales are not
        assertDecimal("1", -2147483648, "1E2147483648");
        assertDecimal("0", -2147483648, "0E2147483648");
        assertDecimal("10", -2147483647, "1.0E2147483648");
        assertDecimal("-1500", -2147483648, "-1.500E2147483651");
    }

    @Test
    public void testParseDecimalWithScaleOutOfRange()
    {
        for (String numeral : new String[]{"1E2147483649", "1.5E2147483650", "0E2147483649", "1E-2147483648", "1.5E-2147483647", "0E-2147483648",
                "1E4294967295", "1E-4294967296", "1E9223372036854775807", "1E9223372036854775808", "1E-9223372036854775809", "1E99999999999999999999999999999999"})
        {
            NumberFormatException e = Assert.assertThrows(numeral, NumberFormatException.class, () -> NumberTools.parsePureDecimal(numeral));
            Assert.assertEquals("Scale of Pure Decimal is not a signed 32-bit integer: '" + numeral + "'", e.getMessage());
        }
    }

    @Test
    public void testParseInvalidDecimal()
    {
        for (String numeral : new String[]{"", ".", "-", "abc", "1.2.3", "1 ", " 1", "1d", "E3", ".E3", "-E3", "1E", "1E+", "1E-", "1E+-3", "1E 3", "1E3 ", "1E3.0", "1E3E4", "1e3e4", "1E3d", "1E\u0663"})
        {
            Assert.assertThrows(numeral, NumberFormatException.class, () -> NumberTools.parsePureDecimal(numeral));
        }
    }

    private void assertCanonicalDecimal(String expected, String unscaledValue, int scale)
    {
        BigDecimal value = new BigDecimal(new BigInteger(unscaledValue), scale);
        String actual = NumberTools.toCanonicalPureDecimal(value);
        Assert.assertEquals(expected, actual);
        Assert.assertEquals(expected, value, NumberTools.parsePureDecimal(actual));
    }

    @SuppressWarnings("deprecation")
    private void assertCanonicalFloat(String expected, String value)
    {
        BigDecimal actual = NumberTools.canonicalizePureFloat(new BigDecimal(value));
        Assert.assertEquals(value, new BigDecimal(expected), actual);
        Assert.assertEquals(value, expected, actual.toPlainString());
        Assert.assertEquals(value, actual, NumberTools.canonicalizePureFloat(actual));
        Assert.assertEquals(value, actual, FloatCoreInstance.canonicalizeBigDecimal(new BigDecimal(value)));
    }

    private void assertParsesToDecimal(String expectedUnscaledValue, int expectedScale, String numeral)
    {
        assertDecimal(expectedUnscaledValue, expectedScale, numeral);
        Assert.assertEquals(numeral, new BigDecimal(numeral), NumberTools.parsePureDecimal(numeral));
    }

    private void assertDecimal(String expectedUnscaledValue, int expectedScale, String numeral)
    {
        BigDecimal value = NumberTools.parsePureDecimal(numeral);
        Assert.assertEquals(numeral, new BigInteger(expectedUnscaledValue), value.unscaledValue());
        Assert.assertEquals(numeral, expectedScale, value.scale());
    }

    @Test
    public void testParseZero()
    {
        assertParsesToInteger(0, "0");
        assertParsesToInteger(0, "+0");
        assertParsesToInteger(0, "-0");
        assertParsesToInteger(0, "00000");
        assertParsesToInteger(0, "-00000");
        assertParsesToInteger(0, "000000000000000000000000000000000000000000");
        assertParsesToInteger(0, "-000000000000000000000000000000000000000000");
        assertParsesToInteger(0, "-+-+-000000000000000000000000000000000000000000");
    }

    @Test
    public void testParseInteger()
    {
        assertParsesToInteger(1, "1");
        assertParsesToInteger(-1, "-1");
        assertParsesToInteger(1, "+1");
        assertParsesToInteger(17, "17");
        assertParsesToInteger(-17, "-17");
        assertParsesToInteger(123456789, "123456789");
        assertParsesToInteger(-123456789, "-123456789");
        assertParsesToInteger(1000000000, "1000000000");
        assertParsesToInteger(-1000000000, "-1000000000");
        assertParsesToInteger(Integer.MAX_VALUE, "2147483647");
        assertParsesToInteger(Integer.MAX_VALUE, "+2147483647");
        assertParsesToInteger(-Integer.MAX_VALUE, "-2147483647");
        assertParsesToInteger(Integer.MIN_VALUE, "-2147483648");
    }

    @Test
    public void testParseIntegerWithLeadingZeros()
    {
        assertParsesToInteger(1, "01");
        assertParsesToInteger(1, "000000000000000000001");
        assertParsesToInteger(-1, "-000000000000000000001");
        assertParsesToInteger(1, "+000000000000000000001");
        assertParsesToInteger(17, "0000017");
        assertParsesToInteger(-17, "-000000017");
        assertParsesToInteger(1000000000, "0001000000000");
        assertParsesToInteger(Integer.MAX_VALUE, "02147483647");
        assertParsesToInteger(Integer.MAX_VALUE, "00000000000000000000000000000002147483647");
        assertParsesToInteger(Integer.MIN_VALUE, "-02147483648");
        assertParsesToInteger(Integer.MIN_VALUE, "-00000000000000000000000000000002147483648");
    }

    @Test
    public void testParseLong()
    {
        assertParsesToLong(2147483648L, "2147483648");
        assertParsesToLong(2147483648L, "+2147483648");
        assertParsesToLong(-2147483649L, "-2147483649");
        assertParsesToLong(9999999999L, "9999999999");
        assertParsesToLong(-9999999999L, "-9999999999");
        assertParsesToLong(10000000000L, "10000000000");
        assertParsesToLong(999999999999999999L, "999999999999999999");
        assertParsesToLong(-999999999999999999L, "-999999999999999999");
        assertParsesToLong(1000000000000000000L, "1000000000000000000");
        assertParsesToLong(-1000000000000000000L, "-1000000000000000000");
        assertParsesToLong(Long.MAX_VALUE, "9223372036854775807");
        assertParsesToLong(-Long.MAX_VALUE, "-9223372036854775807");
        assertParsesToLong(Long.MIN_VALUE, "-9223372036854775808");
    }

    @Test
    public void testParseLongWithLeadingZeros()
    {
        assertParsesToLong(2147483648L, "02147483648");
        assertParsesToLong(2147483648L, "00000000000000000000002147483648");
        assertParsesToLong(-2147483649L, "-00000000000000000000002147483649");
        assertParsesToLong(999999999999999999L, "0999999999999999999");
        assertParsesToLong(1000000000000000000L, "01000000000000000000");
        assertParsesToLong(Long.MAX_VALUE, "09223372036854775807");
        assertParsesToLong(Long.MAX_VALUE, "00000000000000000000000000009223372036854775807");
        assertParsesToLong(Long.MIN_VALUE, "-09223372036854775808");
        assertParsesToLong(Long.MIN_VALUE, "-00000000000000000000000000009223372036854775808");
    }

    @Test
    public void testParseBigInteger()
    {
        assertParsesToBigInteger("9223372036854775808", "9223372036854775808");
        assertParsesToBigInteger("9223372036854775808", "+9223372036854775808");
        assertParsesToBigInteger("-9223372036854775809", "-9223372036854775809");
        assertParsesToBigInteger("9999999999999999999", "9999999999999999999");
        assertParsesToBigInteger("-9999999999999999999", "-9999999999999999999");
        assertParsesToBigInteger("10000000000000000000", "10000000000000000000");
        assertParsesToBigInteger("-10000000000000000000", "-10000000000000000000");
        assertParsesToBigInteger("18446744073709551616", "18446744073709551616");
        assertParsesToBigInteger("123456789012345678901234567890123456789", "123456789012345678901234567890123456789");
        assertParsesToBigInteger("-123456789012345678901234567890123456789", "-123456789012345678901234567890123456789");
    }

    @Test
    public void testParseBigIntegerWithLeadingZeros()
    {
        assertParsesToBigInteger("9223372036854775808", "09223372036854775808");
        assertParsesToBigInteger("9223372036854775808", "00000000000000000000009223372036854775808");
        assertParsesToBigInteger("-9223372036854775809", "-09223372036854775809");
        assertParsesToBigInteger("-9223372036854775809", "-00000000000000000000009223372036854775809");
        assertParsesToBigInteger("123456789012345678901234567890123456789", "000000000000000000000123456789012345678901234567890123456789");
    }

    @Test
    public void testParseSigns()
    {
        assertParsesToInteger(5, "++5");
        assertParsesToInteger(5, "--5");
        assertParsesToInteger(-5, "+-5");
        assertParsesToInteger(-5, "-+5");
        assertParsesToInteger(-5, "---5");
        assertParsesToInteger(5, "+-+-+-+-5");
        assertParsesToInteger(-5, "-+-+-+-+-5");
        assertParsesToInteger(5, "--005");
        assertParsesToInteger(-5, "-+-+-005");
        assertParsesToInteger(0, "--0");
        assertParsesToInteger(0, "+-0");

        // Resolving the signs can change the type
        assertParsesToLong(2147483648L, "--2147483648");
        assertParsesToInteger(Integer.MIN_VALUE, "---2147483648");
        assertParsesToInteger(Integer.MIN_VALUE, "+-+2147483648");
        assertParsesToBigInteger("9223372036854775808", "--9223372036854775808");
        assertParsesToLong(Long.MIN_VALUE, "---9223372036854775808");
        assertParsesToLong(Long.MIN_VALUE, "+-+9223372036854775808");
        assertParsesToBigInteger("9223372036854775808", "-+-0009223372036854775808");
    }

    @Test
    public void testParseManySigns()
    {
        String pluses = repeat("+", 1000);
        String minuses = repeat("-", 1000);

        assertParsesToInteger(5, pluses + "5");
        assertParsesToInteger(5, minuses + "5");
        assertParsesToInteger(-5, minuses + "-5");
        assertParsesToInteger(-5, pluses + "-" + pluses + "5");
        assertParsesToInteger(5, repeat("+-", 1000) + "5");
        assertParsesToInteger(-5, repeat("-+", 1001) + "5");
        assertParsesToInteger(0, minuses + "-0");
        assertParsesToInteger(-17, minuses + "-0000017");

        assertParsesToLong(2147483648L, minuses + "2147483648");
        assertParsesToInteger(Integer.MIN_VALUE, minuses + "-2147483648");
        assertParsesToBigInteger("9223372036854775808", minuses + "9223372036854775808");
        assertParsesToLong(Long.MIN_VALUE, minuses + "-9223372036854775808");
        assertParsesToBigInteger("-123456789012345678901234567890123456789", pluses + "-" + minuses + "123456789012345678901234567890123456789");

        assertInvalid(pluses);
        assertInvalid(minuses);
        assertInvalid(minuses + " 5");
        assertInvalid(minuses + "5" + minuses);
    }

    @Test
    public void testParseAroundBoundaries()
    {
        // Powers of 2 and 10, the numbers either side of each, and their negations
        Set<BigInteger> values = new TreeSet<>();
        for (int i = 0; i <= 130; i++)
        {
            addWithNeighborsAndNegations(values, BigInteger.ONE.shiftLeft(i));
        }
        for (int i = 0; i <= 40; i++)
        {
            addWithNeighborsAndNegations(values, BigInteger.TEN.pow(i));
        }

        String[] zeros = {"", "0", "000000000000000000000"};
        String[] positiveSigns = {"", "+", "--", "-+-", "+-+-+-+-"};
        String[] negativeSigns = {"-", "+-", "---", "-+-+-", "+-+-+-+"};
        for (BigInteger value : values)
        {
            Number expected = smallestType(value);
            String digits = value.abs().toString();
            String[] signs = (value.signum() < 0) ? negativeSigns : positiveSigns;
            for (String sign : signs)
            {
                for (String zero : zeros)
                {
                    assertParsesTo(expected, sign + zero + digits);
                }
            }
        }
    }

    @Test
    public void testParseInvalid()
    {
        assertInvalid("");
        assertInvalid("+");
        assertInvalid("-");
        assertInvalid("+-+-");
        assertInvalid("a");
        assertInvalid("12a");
        assertInvalid("a12");
        assertInvalid("-a12");
        assertInvalid("1.0");
        assertInvalid("1.");
        assertInvalid(".1");
        assertInvalid("1e5");
        assertInvalid("1E5");
        assertInvalid("0x1F");
        assertInvalid("1_000");
        assertInvalid("1,000");
        assertInvalid("5L");
        assertInvalid("5l");
        assertInvalid("5D");
        assertInvalid("5F");
        assertInvalid("5-");
        assertInvalid("5+");
        assertInvalid("-5-");
        assertInvalid("1-2");
        assertInvalid("1+2");
        assertInvalid("00000000000000000000x");
        assertInvalid("9223372036854775808a");
        assertInvalid("123456789012345678901234567890123456789?");
        assertInvalid("123456789012345678901234567890?123456789");
    }

    @Test
    public void testParseWhitespace()
    {
        assertInvalid(" ");
        assertInvalid(" 1");
        assertInvalid("1 ");
        assertInvalid(" 1 ");
        assertInvalid("- 1");
        assertInvalid("+ 1");
        assertInvalid("- -1");
        assertInvalid("-1 -");
        assertInvalid("1 000");
        assertInvalid("\t1");
        assertInvalid("1\t");
        assertInvalid("1\n");
        assertInvalid("\r\n1");
        assertInvalid(" 9223372036854775808");
        assertInvalid("9223372036854775808 ");
        assertInvalid("9223372036854 775808");
        // no-break space, em space, and ideographic space
        assertInvalid("\u00A01");
        assertInvalid("1\u2003");
        assertInvalid("-\u30001");
    }

    @Test
    public void testParseNonAsciiDigitsAndSigns()
    {
        // Java's own parsing accepts these digits, but Pure Integer names use only ASCII
        // Arabic-Indic digit one, fullwidth digit one, Devanagari digit one
        assertInvalid("\u0661");
        assertInvalid("\uFF11");
        assertInvalid("-\u0967");
        assertInvalid("1\u0660");
        assertInvalid(repeat("\u0661", 25));
        // minus sign, fullwidth plus sign, fullwidth hyphen-minus
        assertInvalid("\u22125");
        assertInvalid("\uFF0B5");
        assertInvalid("\uFF0D5");
    }

    private static void addWithNeighborsAndNegations(Set<BigInteger> values, BigInteger value)
    {
        for (BigInteger v : new BigInteger[]{value.subtract(BigInteger.ONE), value, value.add(BigInteger.ONE)})
        {
            values.add(v);
            values.add(v.negate());
        }
    }

    private static Number smallestType(BigInteger value)
    {
        if (value.bitLength() < Integer.SIZE)
        {
            return value.intValue();
        }
        if (value.bitLength() < Long.SIZE)
        {
            return value.longValue();
        }
        return value;
    }

    private static void assertParsesToInteger(int expected, String name)
    {
        assertParsesTo(expected, name);
    }

    private static void assertParsesToLong(long expected, String name)
    {
        assertParsesTo(expected, name);
    }

    private static void assertParsesToBigInteger(String expected, String name)
    {
        assertParsesTo(new BigInteger(expected), name);
    }

    private static void assertParsesTo(Number expected, String name)
    {
        Number actual = NumberTools.parsePureInteger(name);
        Assert.assertEquals(name, expected.getClass(), actual.getClass());
        Assert.assertEquals(name, expected, actual);
    }

    private static void assertInvalid(String name)
    {
        NumberFormatException e = Assert.assertThrows(name, NumberFormatException.class, () -> NumberTools.parsePureInteger(name));
        Assert.assertEquals("Invalid Pure Integer: '" + name + "'", e.getMessage());
    }

    private static String repeat(String string, int count)
    {
        StringBuilder builder = new StringBuilder(string.length() * count);
        for (int i = 0; i < count; i++)
        {
            builder.append(string);
        }
        return builder.toString();
    }
}
