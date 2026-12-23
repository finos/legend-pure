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

package org.finos.legend.pure.runtime.java.compiled.generation.processors.support.coreinstance;

import org.finos.legend.pure.m3.navigation.M3Paths;
import org.finos.legend.pure.m3.navigation.PrimitiveUtilities;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.junit.Assert;
import org.junit.Test;

import java.math.BigDecimal;
import java.math.BigInteger;

public class TestValCoreInstance
{
    @Test
    public void testDecimalNames()
    {
        assertDecimalName("1000", new BigDecimal("1000"));
        assertDecimalName("7.50", new BigDecimal("7.50"));
        assertDecimalName("0.0000000001", new BigDecimal("1e-10"));
        assertDecimalName("1E3", new BigDecimal("1e3"));
        assertDecimalName("-15E2", new BigDecimal("-1.5e3"));
        assertDecimalName("0E5", new BigDecimal("0e5"));
        assertDecimalName("1E2147483648", new BigDecimal(BigInteger.ONE, Integer.MIN_VALUE));
    }

    private void assertDecimalName(String expectedName, BigDecimal value)
    {
        CoreInstance instance = ValCoreInstance.toCoreInstance(value);
        Assert.assertEquals(expectedName, instance.getName());

        // the name reads back as the same Decimal
        CoreInstance fromName = ValCoreInstance.newVal(instance.getName(), M3Paths.Decimal);
        Assert.assertEquals(value, PrimitiveUtilities.getDecimalValue(fromName));
        Assert.assertEquals(instance, fromName);
    }
}
