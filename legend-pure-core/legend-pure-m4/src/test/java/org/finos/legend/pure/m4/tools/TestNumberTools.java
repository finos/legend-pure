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

import org.junit.Assert;
import org.junit.Test;

import java.math.BigInteger;
import java.util.Set;
import java.util.TreeSet;

public class TestNumberTools
{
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
