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

import java.math.BigDecimal;
import java.math.BigInteger;

public class NumberTools
{
    private NumberTools()
    {
        // Utility class
    }

    /**
     * Parse the name of a Pure Integer into the smallest of {@link Integer}, {@link Long}, and {@link BigInteger}
     * that holds its value. A name is any number of signs ({@code +} or {@code -}), followed by one or more ASCII
     * decimal digits. The value is negative if the name has an odd number of {@code -} signs. Leading zeros do not
     * affect the type of the result. Whitespace is not allowed anywhere.
     *
     * @param name Pure Integer name
     * @return the value as an Integer, Long, or BigInteger
     * @throws NumberFormatException if name is not a valid Pure Integer name
     */
    public static Number parsePureInteger(String name)
    {
        int length = name.length();

        // Resolve the signs to one
        int index = 0;
        boolean negative = false;
        while (index < length)
        {
            char c = name.charAt(index);
            if (c == '-')
            {
                negative = !negative;
            }
            else if (c != '+')
            {
                break;
            }
            index++;
        }

        // Skip leading zeros, then check that only digits follow
        int digitsStart = index;
        while ((index < length) && (name.charAt(index) == '0'))
        {
            index++;
        }
        int significantStart = index;
        while ((index < length) && ('0' <= name.charAt(index)) && (name.charAt(index) <= '9'))
        {
            index++;
        }
        if ((digitsStart == length) || (index < length))
        {
            throw new NumberFormatException("Invalid Pure Integer: '" + name + "'");
        }

        // Up to 18 significant digits always fit in a long
        if ((length - significantStart) <= 18)
        {
            long value = 0L;
            for (int i = significantStart; i < length; i++)
            {
                value = (10L * value) + (name.charAt(i) - '0');
            }
            if (negative)
            {
                value = -value;
            }
            if ((Integer.MIN_VALUE <= value) && (value <= Integer.MAX_VALUE))
            {
                return (int) value;
            }
            return value;
        }

        // With 19 or more, the magnitude is at least 10^18, too big for an int
        String digits = name.substring(significantStart);
        BigInteger value = new BigInteger(negative ? ('-' + digits) : digits);
        if (value.bitLength() < Long.SIZE)
        {
            return value.longValue();
        }
        return value;
    }

    /**
     * Parse the numeral of a Pure Decimal, without the {@code d} or {@code D} that ends a literal. The scale of the
     * result is the number of digits after the point less the exponent, and it may be any signed 32-bit integer.
     * <p>
     * This gives the same value as {@link BigDecimal#BigDecimal(String)} wherever that accepts the numeral. Before
     * JDK 21, though, that rejects some numerals because of their exponents even when their scales are in range, such as
     * {@code 1E2147483648}, whose scale is -2147483648. This accepts them on every JDK.
     *
     * @param numeral Pure Decimal numeral
     * @return Decimal value
     * @throws NumberFormatException if numeral is not a valid numeral, or if its scale is out of range
     */
    public static BigDecimal parsePureDecimal(String numeral)
    {
        int length = numeral.length();
        int exponentIndex = 0;
        while ((exponentIndex < length) && (numeral.charAt(exponentIndex) != 'E') && (numeral.charAt(exponentIndex) != 'e'))
        {
            exponentIndex++;
        }
        if (exponentIndex == length)
        {
            return new BigDecimal(numeral);
        }

        BigDecimal coefficient = new BigDecimal(numeral.substring(0, exponentIndex));
        int index = exponentIndex + 1;
        boolean negativeExponent = (index < length) && (numeral.charAt(index) == '-');
        if (negativeExponent || ((index < length) && (numeral.charAt(index) == '+')))
        {
            index++;
        }
        if (index == length)
        {
            throw new NumberFormatException("Invalid Pure Decimal: '" + numeral + "'");
        }
        long exponent = 0L;
        for (; index < length; index++)
        {
            char c = numeral.charAt(index);
            if ((c < '0') || (c > '9'))
            {
                throw new NumberFormatException("Invalid Pure Decimal: '" + numeral + "'");
            }
            // Once the exponent is this large, the scale is out of range whatever the other digits are
            if (exponent <= (2L * Integer.MAX_VALUE) + 1L)
            {
                exponent = (10L * exponent) + (c - '0');
            }
        }

        long scale = negativeExponent ? (coefficient.scale() + exponent) : (coefficient.scale() - exponent);
        if ((scale < Integer.MIN_VALUE) || (scale > Integer.MAX_VALUE))
        {
            throw new NumberFormatException("Scale of Pure Decimal is not a signed 32-bit integer: '" + numeral + "'");
        }
        return new BigDecimal(coefficient.unscaledValue(), (int) scale);
    }

    /**
     * Get the canonical numeral of a Pure Decimal, without a {@code D} at the end. This is what names a Decimal in the
     * compiled graph. {@link #parsePureDecimal} reads it back as exactly the same Decimal, with the same unscaled value
     * and scale.
     * <p>
     * If the scale is zero or more, this is the plain numeral with as many digits after the point as the scale, such as
     * {@code 1000} or {@code 7.50}. No plain numeral has a negative scale. For that, this is the unscaled value,
     * {@code E}, and the negated scale, such as {@code 1E3} or {@code 15E2}.
     *
     * @param value Pure Decimal value
     * @return canonical numeral
     */
    public static String toCanonicalPureDecimal(BigDecimal value)
    {
        int scale = value.scale();
        return (scale < 0) ? (value.unscaledValue() + "E" + -((long) scale)) : value.toPlainString();
    }

    /**
     * Get the canonical value of a Pure Float. This is the same number, with at least one digit after the point, and no
     * more than are needed. So the plain string of the result is the canonical numeral of the Float, such as
     * {@code 1000.0} or {@code 7.5}, and values that are numerically equal have the same one.
     *
     * @param value Pure Float value
     * @return canonical value
     */
    public static BigDecimal canonicalizePureFloat(BigDecimal value)
    {
        String plainString = value.toPlainString();
        int decimalIndex = plainString.indexOf('.');
        if (decimalIndex == -1)
        {
            return new BigDecimal(plainString + ".0");
        }

        int index = plainString.length() - 1;
        while ((index > decimalIndex) && (plainString.charAt(index) == '0'))
        {
            index--;
        }
        return (++index < plainString.length()) ?
               new BigDecimal(plainString.substring(0, Math.max(index, decimalIndex + 2))) :
               value;
    }
}
