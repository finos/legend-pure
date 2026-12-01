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

package org.finos.legend.pure.m3.tests.function.base.string;

import org.finos.legend.pure.m3.navigation.M3Properties;
import org.finos.legend.pure.m3.navigation.PrimitiveUtilities;
import org.finos.legend.pure.m3.navigation.ValueSpecificationBootstrap;
import org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiled;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

/**
 * Tests {@code toString}, directly and through {@code format}'s {@code %s}, on a {@code Byte}, which Pure source
 * cannot write in a function body because it has no literal. The values reach Pure through parameters.
 */
public abstract class AbstractTestToString extends AbstractPureTestWithCoreCompiled
{
    private static final String SOURCE = "function test::show(value:Any[1]):String[1]\n" +
            "{\n" +
            "    $value->toString()\n" +
            "}\n" +
            "\n" +
            "function test::formatString(value:Any[1]):String[1]\n" +
            "{\n" +
            "    format('%s', $value)\n" +
            "}\n";

    @Before
    public void compileSource()
    {
        compileTestSource("fromString.pure", SOURCE);
    }

    @After
    public void cleanRuntime()
    {
        runtime.delete("fromString.pure");
        runtime.compile();
    }

    @Test
    public void testByteToString()
    {
        assertString("00", repository.newByteCoreInstance((byte) 0));
        assertString("01", repository.newByteCoreInstance((byte) 1));
        assertString("0A", repository.newByteCoreInstance((byte) 10));
        assertString("10", repository.newByteCoreInstance((byte) 16));
        assertString("7F", repository.newByteCoreInstance((byte) 127));
        assertString("80", repository.newByteCoreInstance((byte) -128));
        assertString("FF", repository.newByteCoreInstance((byte) -1));
    }

    private void assertString(String expected, CoreInstance value)
    {
        Assert.assertEquals(expected, executeWithArgument("test::show(Any[1]):String[1]", value));
        Assert.assertEquals(expected, executeWithArgument("test::formatString(Any[1]):String[1]", value));
    }

    private String executeWithArgument(String functionDescriptor, CoreInstance value)
    {
        CoreInstance result = execute(functionDescriptor, ValueSpecificationBootstrap.wrapValueSpecification(value, true, processorSupport));
        return PrimitiveUtilities.getStringValue(result.getValueForMetaPropertyToOne(M3Properties.values));
    }
}
