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
import org.finos.legend.pure.m4.coreinstance.primitive.IntegerCoreInstance;
import org.junit.Assert;
import org.junit.Test;

import java.math.BigInteger;

public class TestModelRepository
{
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
