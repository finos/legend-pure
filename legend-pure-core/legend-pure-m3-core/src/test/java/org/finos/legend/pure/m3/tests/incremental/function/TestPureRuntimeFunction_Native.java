// Copyright 2027 Goldman Sachs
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

package org.finos.legend.pure.m3.tests.incremental.function;

import org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiledPlatform;
import org.finos.legend.pure.m3.tests.RuntimeTestScriptBuilder;
import org.finos.legend.pure.m3.tests.RuntimeVerifier;
import org.junit.After;
import org.junit.BeforeClass;
import org.junit.Test;

public class TestPureRuntimeFunction_Native extends AbstractPureTestWithCoreCompiledPlatform
{
    private static final String CLASS_SOURCE = "Class test::A{}\n";
    private static final String CHANGED_CLASS_SOURCE = "Class test::A\n{\n  name : String[0..1];\n}\n";

    @BeforeClass
    public static void setUp()
    {
        setUpRuntime(getExtra());
    }

    @After
    public void cleanRuntime()
    {
        runtime.delete("class.pure");
        runtime.delete("native.pure");
        runtime.delete("user.pure");
        runtime.compile();
    }

    @Test
    public void testChangeReturnType()
    {
        testChangeClass(
                "native function test::get():test::A[*];\n",
                "function test::use(a:test::A[*]):test::A[*]\n{\n  $a\n}\n" +
                        "function test::go():test::A[*]\n{\n  test::use(test::get())\n}\n");
    }

    @Test
    public void testChangeReturnTypeArgument()
    {
        testChangeClass(
                "native function test::get():Class<test::A>[1];\n",
                "function test::use(c:Class<test::A>[1]):Boolean[1]\n{\n  true\n}\n" +
                        "function test::go():Boolean[1]\n{\n  test::use(test::get())\n}\n");
    }

    @Test
    public void testChangeReturnFunctionType()
    {
        testChangeClass(
                "native function test::get():meta::pure::metamodel::function::Function<{test::A[1]->test::A[1]}>[1];\n",
                "function test::use(f:meta::pure::metamodel::function::Function<{test::A[1]->test::A[1]}>[1]):Boolean[1]\n{\n  true\n}\n" +
                        "function test::go():Boolean[1]\n{\n  test::use(test::get())\n}\n");
    }

    @Test
    public void testChangeParameterType()
    {
        testChangeClass(
                "native function test::accept(a:test::A[*]):Boolean[1];\n",
                "function test::go(a:test::A[*]):Boolean[1]\n{\n  test::accept($a)\n}\n");
    }

    @Test
    public void testDeleteReturnType()
    {
        RuntimeVerifier.verifyOperationIsStable(
                new RuntimeTestScriptBuilder()
                        .createInMemorySource("class.pure", CLASS_SOURCE)
                        .createInMemorySource("native.pure", "native function test::get():test::A[*];\n")
                        .compile(),
                new RuntimeTestScriptBuilder()
                        .deleteSource("class.pure")
                        .compileWithExpectedCompileFailure("test::A has not been defined!", "native.pure", 1, 35)
                        .createInMemorySource("class.pure", CLASS_SOURCE)
                        .compile(),
                runtime, functionExecution, this.getAdditionalVerifiers());
    }

    private void testChangeClass(String nativeSource, String userSource)
    {
        RuntimeVerifier.verifyOperationIsStable(
                new RuntimeTestScriptBuilder()
                        .createInMemorySource("class.pure", CLASS_SOURCE)
                        .createInMemorySource("native.pure", nativeSource)
                        .createInMemorySource("user.pure", userSource)
                        .compile(),
                new RuntimeTestScriptBuilder()
                        .updateSource("class.pure", CHANGED_CLASS_SOURCE)
                        .compile()
                        .updateSource("class.pure", CLASS_SOURCE)
                        .compile(),
                runtime, functionExecution, this.getAdditionalVerifiers());
    }
}
