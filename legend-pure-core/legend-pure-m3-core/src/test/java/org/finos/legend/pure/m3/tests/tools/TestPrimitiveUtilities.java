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

package org.finos.legend.pure.m3.tests.tools;

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Sets;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.set.MutableSet;
import org.finos.legend.pure.m3.navigation.Instance;
import org.finos.legend.pure.m3.navigation.M3Paths;
import org.finos.legend.pure.m3.navigation.PrimitiveUtilities;
import org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiled;
import org.finos.legend.pure.m4.ModelRepository;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

import java.math.BigInteger;
import java.util.Locale;

public class TestPrimitiveUtilities extends AbstractPureTestWithCoreCompiled
{
    @BeforeClass
    public static void setUp()
    {
        setUpRuntime();
    }

    @Test
    public void testGetPrimitiveTypes()
    {
        MutableSet<CoreInstance> expected = repository.getTopLevels().select(topLevel -> Instance.instanceOf(topLevel, M3Paths.PrimitiveType, processorSupport), Sets.mutable.empty());
        Assert.assertEquals(expected, PrimitiveUtilities.getPrimitiveTypes(repository).toSet());
        Assert.assertEquals(expected, PrimitiveUtilities.getPrimitiveTypes(repository, Sets.mutable.empty()));
        Assert.assertEquals(expected, PrimitiveUtilities.getPrimitiveTypes(processorSupport).toSet());
        Assert.assertEquals(expected, PrimitiveUtilities.getPrimitiveTypes(processorSupport, Sets.mutable.empty()));
    }

    @Test
    public void testForEachPrimitiveType()
    {
        MutableSet<CoreInstance> expected = repository.getTopLevels().select(topLevel -> Instance.instanceOf(topLevel, M3Paths.PrimitiveType, processorSupport), Sets.mutable.empty());

        MutableList<CoreInstance> actual = Lists.mutable.empty();
        PrimitiveUtilities.forEachPrimitiveType(repository, actual::add);
        Assert.assertEquals(expected, actual.toSet());
        Assert.assertEquals(actual.toSet().size(), actual.size());

        actual.clear();
        PrimitiveUtilities.forEachPrimitiveType(processorSupport, actual::add);
        Assert.assertEquals(expected, actual.toSet());
        Assert.assertEquals(actual.toSet().size(), actual.size());
    }

    @Test
    public void testByteToHexString()
    {
        Assert.assertEquals("00", PrimitiveUtilities.byteToHexString((byte) 0));
        Assert.assertEquals("01", PrimitiveUtilities.byteToHexString((byte) 1));
        Assert.assertEquals("0A", PrimitiveUtilities.byteToHexString((byte) 10));
        Assert.assertEquals("10", PrimitiveUtilities.byteToHexString((byte) 16));
        Assert.assertEquals("7F", PrimitiveUtilities.byteToHexString(Byte.MAX_VALUE));
        Assert.assertEquals("80", PrimitiveUtilities.byteToHexString(Byte.MIN_VALUE));
        Assert.assertEquals("FF", PrimitiveUtilities.byteToHexString((byte) -1));

        // every byte, against an independent rendering
        for (int i = Byte.MIN_VALUE; i <= Byte.MAX_VALUE; i++)
        {
            Assert.assertEquals(String.format(Locale.ROOT, "%02X", i & 0xFF), PrimitiveUtilities.byteToHexString((byte) i));
        }
    }

    @Test
    public void testGetIntegerValueFromIntegerInstance()
    {
        assertIntegerValue(17, repository.newIntegerCoreInstance(17));
        assertIntegerValue(Long.MIN_VALUE, repository.newIntegerCoreInstance(Long.MIN_VALUE));
        assertIntegerValue(new BigInteger("123456789012345678901234567890"), repository.newIntegerCoreInstance(new BigInteger("123456789012345678901234567890")));
    }

    @Test
    public void testGetIntegerValueFromName()
    {
        // Instances that are not IntegerCoreInstances, so only their names give their values
        ModelRepository nameRepository = new ModelRepository();

        assertIntegerValue(1, nameRepository.newUnknownTypeCoreInstance("000000000000000000001", null));
        assertIntegerValue(-1, nameRepository.newUnknownTypeCoreInstance("-000000000000000000001", null));
        assertIntegerValue(0, nameRepository.newUnknownTypeCoreInstance("-+-00000", null));
        assertIntegerValue(5, nameRepository.newUnknownTypeCoreInstance("--5", null));
        assertIntegerValue(-5, nameRepository.newUnknownTypeCoreInstance("+-+5", null));
        assertIntegerValue(Integer.MAX_VALUE, nameRepository.newUnknownTypeCoreInstance("00000000000000000000002147483647", null));
        assertIntegerValue(Integer.MIN_VALUE, nameRepository.newUnknownTypeCoreInstance("---2147483648", null));
        assertIntegerValue(2147483648L, nameRepository.newUnknownTypeCoreInstance("--2147483648", null));
        assertIntegerValue(Long.MAX_VALUE, nameRepository.newUnknownTypeCoreInstance("00000000000000000000009223372036854775807", null));
        assertIntegerValue(Long.MIN_VALUE, nameRepository.newUnknownTypeCoreInstance("-+-+-9223372036854775808", null));
        assertIntegerValue(new BigInteger("9223372036854775808"), nameRepository.newUnknownTypeCoreInstance("--09223372036854775808", null));
        assertIntegerValue(new BigInteger("-123456789012345678901234567890"), nameRepository.newUnknownTypeCoreInstance("-000123456789012345678901234567890", null));

        CoreInstance withSpace = nameRepository.newUnknownTypeCoreInstance(" 1", null);
        Assert.assertThrows(NumberFormatException.class, () -> PrimitiveUtilities.getIntegerValue(withSpace));
        CoreInstance onlySigns = nameRepository.newUnknownTypeCoreInstance("+-", null);
        Assert.assertThrows(NumberFormatException.class, () -> PrimitiveUtilities.getIntegerValue(onlySigns));
        CoreInstance notAnInteger = nameRepository.newUnknownTypeCoreInstance("1.0", null);
        Assert.assertThrows(NumberFormatException.class, () -> PrimitiveUtilities.getIntegerValue(notAnInteger));
    }

    private static void assertIntegerValue(Number expected, CoreInstance instance)
    {
        Number actual = PrimitiveUtilities.getIntegerValue(instance);
        Assert.assertEquals(instance.getName(), expected.getClass(), actual.getClass());
        Assert.assertEquals(instance.getName(), expected, actual);
    }
}
