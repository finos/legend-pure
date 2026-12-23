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

package org.finos.legend.pure.runtime.java.compiled.pct.features;

import org.finos.legend.pure.m3.execution.FunctionExecution;
import org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiled;
import org.finos.legend.pure.m3.tests.AbstractTestMeasure;
import org.finos.legend.pure.runtime.java.compiled.execution.FunctionExecutionCompiledBuilder;
import org.finos.legend.pure.runtime.java.compiled.factory.JavaModelFactoryRegistryLoader;
import org.junit.BeforeClass;
import org.junit.Test;

public class TestMeasureCompiled extends AbstractTestMeasure
{
    @BeforeClass
    public static void setUp()
    {
        AbstractPureTestWithCoreCompiled.setUpRuntime(getFunctionExecution(), JavaModelFactoryRegistryLoader.loader());
    }

    @Test
    public void testQuantityToString()
    {
        compileTestSource("testModel.pure", "Measure pkg::Mass\n" +
                "{\n" +
                "   *Gram: x -> $x;\n" +
                "}\n");
        compileTestSource("testFunc.pure", "import pkg::*;\n" +
                "function testFunc():Any[*]\n" +
                "{\n" +
                "   assertEquals('5 pkg::Mass~Gram', 5 Mass~Gram->toString());\n" +
                "   assertEquals('7.50 pkg::Mass~Gram', 7.50d Mass~Gram->toString());\n" +
                "   assertEquals('1000 pkg::Mass~Gram', 1e3d Mass~Gram->toString());\n" +
                "}\n");
        execute("testFunc():Any[*]");
    }

    protected static FunctionExecution getFunctionExecution()
    {
        return new FunctionExecutionCompiledBuilder().build();
    }
}
