// Copyright 2020 Goldman Sachs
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

package org.finos.legend.pure.m4;

import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.finos.legend.pure.m4.coreinstance.primitive.DecimalCoreInstance;
import org.finos.legend.pure.m4.coreinstance.primitive.IntegerCoreInstance;
import org.junit.Assert;
import org.junit.Test;

import java.math.BigDecimal;
import java.math.BigInteger;

public class TestModelRepository
{
    @Test
    public void testNewDecimalCoreInstanceFromName()
    {
        ModelRepository repository = new ModelRepository();

        // Scale of zero or more: no exponent
        assertDecimalInstance("1000", 0, "1000", repository.newDecimalCoreInstance("1000d"));
        assertDecimalInstance("150", 1, "15.0", repository.newDecimalCoreInstance("1.50e1d"));
        assertDecimalInstance("123456", 1, "12345.6", repository.newDecimalCoreInstance("123.456e2d"));
        assertDecimalInstance("750", 2, "7.50", repository.newDecimalCoreInstance("007.50D"));
        assertDecimalInstance("5", 1, "0.5", repository.newDecimalCoreInstance(".5d"));
        assertDecimalInstance("-125", 3, "-0.125", repository.newDecimalCoreInstance("-1.25e-1d"));
        assertDecimalInstance("1", 10, "0.0000000001", repository.newDecimalCoreInstance("1e-10d"));
        assertDecimalInstance("0", 1, "0.0", repository.newDecimalCoreInstance("-0.0d"));
        assertDecimalInstance("0", 2, "0.00", repository.newDecimalCoreInstance("-0e-2d"));

        // Negative scale: the unscaled value, E, and the negated scale
        assertDecimalInstance("1", -3, "1E3", repository.newDecimalCoreInstance("1e3d"));
        assertDecimalInstance("10", -2, "10E2", repository.newDecimalCoreInstance("1.0e3d"));
        assertDecimalInstance("15", -2, "15E2", repository.newDecimalCoreInstance("+1.5e+3D"));
        assertDecimalInstance("15", -2, "15E2", repository.newDecimalCoreInstance("15e2d"));
        assertDecimalInstance("15", -2, "15E2", repository.newDecimalCoreInstance("0.15e4d"));
        assertDecimalInstance("-15", -2, "-15E2", repository.newDecimalCoreInstance("-1.5e3d"));
        assertDecimalInstance("150", -1, "150E1", repository.newDecimalCoreInstance("1.50e3d"));
        assertDecimalInstance("0", -5, "0E5", repository.newDecimalCoreInstance("0e5d"));
        assertDecimalInstance("0", -5, "0E5", repository.newDecimalCoreInstance("-0e5d"));
        assertDecimalInstance("12345678901234567890123", -10, "12345678901234567890123E10", repository.newDecimalCoreInstance("12345678901234567890123e10"));
        assertDecimalInstance("1", -2147483647, "1E2147483647", repository.newDecimalCoreInstance("1e2147483647d"));
    }

    @Test
    public void testNewDecimalCoreInstanceWithScaleOutOfRange()
    {
        ModelRepository repository = new ModelRepository();
        IllegalArgumentException e = Assert.assertThrows(IllegalArgumentException.class, () -> repository.newDecimalCoreInstance(new BigDecimal(BigInteger.ONE, Integer.MIN_VALUE)));
        Assert.assertEquals("Decimal scale out of range (minimum -2147483647): 1E+2147483648", e.getMessage());
    }

    private void assertDecimalInstance(String expectedUnscaledValue, int expectedScale, String expectedName, DecimalCoreInstance instance)
    {
        BigDecimal expectedValue = new BigDecimal(new BigInteger(expectedUnscaledValue), expectedScale);
        Assert.assertEquals(expectedName, expectedValue, instance.getValue());
        Assert.assertEquals(expectedName, instance.getName());

        // The name reads back as the same Decimal
        DecimalCoreInstance fromName = new ModelRepository().newDecimalCoreInstance(instance.getName());
        Assert.assertEquals(expectedName, expectedValue, fromName.getValue());
        Assert.assertEquals(expectedName, fromName.getName());
    }

    @Test
    public void testNewIntegerCoreInstanceFromName()
    {
        ModelRepository repository = new ModelRepository();

        assertIntegerInstance(1, "1", repository.newIntegerCoreInstance("000000000000000000001"));
        assertIntegerInstance(-1, "-1", repository.newIntegerCoreInstance("-000000000000000000001"));
        assertIntegerInstance(5, "5", repository.newIntegerCoreInstance("--5"));
        assertIntegerInstance(-5, "-5", repository.newIntegerCoreInstance("+-+005"));
        assertIntegerInstance(Integer.MAX_VALUE, "2147483647", repository.newIntegerCoreInstance("00000000000000000000002147483647"));
        assertIntegerInstance(Integer.MIN_VALUE, "-2147483648", repository.newIntegerCoreInstance("---2147483648"));
        assertIntegerInstance(2147483648L, "2147483648", repository.newIntegerCoreInstance("--2147483648"));
        assertIntegerInstance(Long.MAX_VALUE, "9223372036854775807", repository.newIntegerCoreInstance("00000000000000000000009223372036854775807"));
        assertIntegerInstance(Long.MIN_VALUE, "-9223372036854775808", repository.newIntegerCoreInstance("-+-+-9223372036854775808"));
        assertIntegerInstance(new BigInteger("9223372036854775808"), "9223372036854775808", repository.newIntegerCoreInstance("--09223372036854775808"));

        // Small values come from the cache however they are written
        Assert.assertSame(repository.newIntegerCoreInstance(1), repository.newIntegerCoreInstance("000000000000000000001"));
        Assert.assertSame(repository.newIntegerCoreInstance(0), repository.newIntegerCoreInstance("-+-0000"));

        Assert.assertThrows(NumberFormatException.class, () -> repository.newIntegerCoreInstance(""));
        Assert.assertThrows(NumberFormatException.class, () -> repository.newIntegerCoreInstance("--"));
        Assert.assertThrows(NumberFormatException.class, () -> repository.newIntegerCoreInstance(" 1"));
        Assert.assertThrows(NumberFormatException.class, () -> repository.newIntegerCoreInstance("1 "));
        Assert.assertThrows(NumberFormatException.class, () -> repository.newIntegerCoreInstance("- 1"));
        Assert.assertThrows(NumberFormatException.class, () -> repository.newIntegerCoreInstance("1.0"));
    }

    @Test
    public void testNewIntegerCoreInstanceFromNameWithSyntheticId()
    {
        ModelRepository repository = new ModelRepository();

        CoreInstance intInstance = repository.newIntegerCoreInstance("0000000000000000000002000", 1234567);
        assertIntegerInstance(2000, "2000", intInstance);
        Assert.assertEquals(1234567, intInstance.getSyntheticId());

        CoreInstance longInstance = repository.newIntegerCoreInstance("--0009223372036854775807", 2345678);
        assertIntegerInstance(Long.MAX_VALUE, "9223372036854775807", longInstance);
        Assert.assertEquals(2345678, longInstance.getSyntheticId());

        CoreInstance bigIntegerInstance = repository.newIntegerCoreInstance("---0009223372036854775809", 3456789);
        assertIntegerInstance(new BigInteger("-9223372036854775809"), "-9223372036854775809", bigIntegerInstance);
        Assert.assertEquals(3456789, bigIntegerInstance.getSyntheticId());
    }

    @Test
    public void testNewCoreInstanceWithIntegerClassifier()
    {
        ModelRepository repository = new ModelRepository();
        CoreInstance integerType = repository.getOrCreateTopLevel(ModelRepository.INTEGER_TYPE_NAME, null);

        assertIntegerInstance(1, "1", repository.newCoreInstance("000000000000000000001", integerType, null));
        assertIntegerInstance(-2147483649L, "-2147483649", repository.newCoreInstance("+-002147483649", integerType, null));
        assertIntegerInstance(new BigInteger("123456789012345678901234567890"), "123456789012345678901234567890", repository.newCoreInstance("--000123456789012345678901234567890", integerType, null));
        Assert.assertThrows(NumberFormatException.class, () -> repository.newCoreInstance(" 1", integerType, null));
    }

    private static void assertIntegerInstance(Number expectedValue, String expectedName, CoreInstance instance)
    {
        Assert.assertTrue(instance.getClass().getName(), instance instanceof IntegerCoreInstance);
        Number value = ((IntegerCoreInstance) instance).getValue();
        Assert.assertEquals(expectedName, expectedValue.getClass(), value.getClass());
        Assert.assertEquals(expectedName, expectedValue, value);
        Assert.assertEquals(expectedName, instance.getName());
        Assert.assertEquals(ModelRepository.INTEGER_TYPE_NAME, instance.getClassifier().getName());
    }

    @Test
    public void testIsAnonymousInstanceName()
    {
        Assert.assertTrue(ModelRepository.isAnonymousInstanceName("@_0000001234"));

        Assert.assertFalse(ModelRepository.isAnonymousInstanceName(null));
        Assert.assertFalse(ModelRepository.isAnonymousInstanceName(""));
        Assert.assertFalse(ModelRepository.isAnonymousInstanceName("Class"));
        Assert.assertFalse(ModelRepository.isAnonymousInstanceName("Package"));
        Assert.assertFalse(ModelRepository.isAnonymousInstanceName("@"));
        Assert.assertFalse(ModelRepository.isAnonymousInstanceName("@1234"));
        Assert.assertFalse(ModelRepository.isAnonymousInstanceName("@abcd"));
        Assert.assertFalse(ModelRepository.isAnonymousInstanceName("@_"));
        Assert.assertFalse(ModelRepository.isAnonymousInstanceName("@_abcd"));
        Assert.assertFalse(ModelRepository.isAnonymousInstanceName("@_a234"));
        Assert.assertFalse(ModelRepository.isAnonymousInstanceName("@_1234a"));
        Assert.assertFalse(ModelRepository.isAnonymousInstanceName("@_1_5_67"));
    }
}
