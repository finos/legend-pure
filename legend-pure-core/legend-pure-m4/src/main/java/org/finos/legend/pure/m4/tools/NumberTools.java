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
}
