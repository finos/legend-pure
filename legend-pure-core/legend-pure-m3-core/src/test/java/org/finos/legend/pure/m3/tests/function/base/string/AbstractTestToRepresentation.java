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
 * Tests {@code toRepresentation}, directly and through {@code format}'s {@code %r}, on values that Pure source cannot
 * write in a function body: a {@code Byte}, which has no literal, and {@code %latest}, which can appear only in
 * milestoning expressions. The values reach Pure through parameters.
 */
public abstract class AbstractTestToRepresentation extends AbstractPureTestWithCoreCompiled
{
    private static final String SOURCE = "function test::represent(value:Any[1]):String[1]\n" +
            "{\n" +
            "    $value->toRepresentation()\n" +
            "}\n" +
            "\n" +
            "function test::formatRepresentation(value:Any[1]):String[1]\n" +
            "{\n" +
            "    format('%r', $value)\n" +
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
    public void testByteToRepresentation()
    {
        assertRepresentation("<00 instanceOf Byte>", repository.newByteCoreInstance((byte) 0));
        assertRepresentation("<01 instanceOf Byte>", repository.newByteCoreInstance((byte) 1));
        assertRepresentation("<0A instanceOf Byte>", repository.newByteCoreInstance((byte) 10));
        assertRepresentation("<10 instanceOf Byte>", repository.newByteCoreInstance((byte) 16));
        assertRepresentation("<7F instanceOf Byte>", repository.newByteCoreInstance((byte) 127));
        assertRepresentation("<80 instanceOf Byte>", repository.newByteCoreInstance((byte) -128));
        assertRepresentation("<FF instanceOf Byte>", repository.newByteCoreInstance((byte) -1));
    }

    @Test
    public void testLatestDateToRepresentation()
    {
        assertRepresentation("%latest", repository.newLatestDateCoreInstance());
    }

    private void assertRepresentation(String expected, CoreInstance value)
    {
        Assert.assertEquals(expected, executeWithArgument("test::represent(Any[1]):String[1]", value));
        Assert.assertEquals(expected, executeWithArgument("test::formatRepresentation(Any[1]):String[1]", value));
    }

    private String executeWithArgument(String functionDescriptor, CoreInstance value)
    {
        CoreInstance result = execute(functionDescriptor, ValueSpecificationBootstrap.wrapValueSpecification(value, true, processorSupport));
        return PrimitiveUtilities.getStringValue(result.getValueForMetaPropertyToOne(M3Properties.values));
    }
}
