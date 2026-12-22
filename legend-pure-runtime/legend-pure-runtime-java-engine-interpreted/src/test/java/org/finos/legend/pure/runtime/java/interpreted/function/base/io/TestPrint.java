// Copyright 2025 Goldman Sachs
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

package org.finos.legend.pure.runtime.java.interpreted.function.base.io;

import org.finos.legend.pure.m3.execution.FunctionExecution;
import org.finos.legend.pure.m3.tests.function.base.io.AbstractTestPrint;
import org.finos.legend.pure.runtime.java.interpreted.FunctionExecutionInterpreted;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

public class TestPrint extends AbstractTestPrint
{
    @BeforeClass
    public static void setUp()
    {
        setUpRuntime(getFunctionExecution());
    }

    @Test
    public void testPrintDecimalWithExponent()
    {
        compileTestSource("fromString.pure", "function testPrintDecimalWithExponent():Nil[0]\n" +
                "{\n" +
                "    print(1e3d, 1);\n" +
                "    print([1e3d, 7.50d], 1);\n" +
                "}\n");
        this.execute("testPrintDecimalWithExponent():Nil[0]");
        Assert.assertEquals("1000", functionExecution.getConsole().getLine(0));
        Assert.assertEquals("[\n" +
                "   1000\n" +
                "   7.50\n" +
                "]", functionExecution.getConsole().getLine(1));
    }

    protected static FunctionExecution getFunctionExecution()
    {
        return new FunctionExecutionInterpreted();
    }
}
