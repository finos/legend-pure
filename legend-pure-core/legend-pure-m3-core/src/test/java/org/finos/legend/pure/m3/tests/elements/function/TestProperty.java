// Copyright 2023 Goldman Sachs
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

package org.finos.legend.pure.m3.tests.elements.function;

import org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiledPlatform;
import org.finos.legend.pure.m4.exception.PureCompilationException;
import org.finos.legend.pure.m4.serialization.grammar.antlr.PureParserException;
import org.junit.After;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

public class TestProperty extends AbstractPureTestWithCoreCompiledPlatform
{
    @BeforeClass
    public static void setUp()
    {
        setUpRuntime(getExtra());
    }

    @After
    public void clearRuntime()
    {
        runtime.delete("fromString.pure");
        runtime.delete("fromString2.pure");
        runtime.delete("fromString3.pure");
        runtime.compile();
    }

    @Test
    public void testNewWithProperty()
    {
        PureCompilationException e = Assert.assertThrows(PureCompilationException.class, () -> compileTestSource("fromString.pure",
                "Class A{name : String[1];}\n" +
                        "function myFunc():A[1]\n" +
                        "{\n" +
                        "    ^A(nameError = 'ok');\n" +
                        "}\n"));
        assertPureException(PureCompilationException.class, "The property 'nameError' can't be found in the type 'A' or in its hierarchy.", 4, 8, e);
    }

    @Test
    public void testNewWithQuotedPropertyError()
    {
        PureCompilationException e = Assert.assertThrows(PureCompilationException.class, () -> compileTestSource("fromString.pure",
                "Class A{name : String[1];}\n" +
                        "function myFunc():A[1]\n" +
                        "{\n" +
                        "    ^A('first name' = 'ok');\n" +
                        "}\n"));
        assertPureException(PureCompilationException.class, "The property 'first name' can't be found in the type 'A' or in its hierarchy.", 4, 8, e);
    }

    @Test
    public void testNewWithQuotedPropertyOk()
    {
        compileTestSource("fromString.pure", "Class A{name : String[1];}\n" +
                "function myFunc():A[1]\n" +
                "{\n" +
                "    ^A('name' = 'ok');\n" +
                "}\n");

    }

    @Test
    public void testQuotedPropertyAccessOk()
    {
        compileTestSource("fromString.pure", "Class A{name : String[1];}\n" +
                "function myFunc():A[1]\n" +
                "{\n" +
                "    A.all()->filter(a|$a.'name' == 'ok')->toOne();\n" +
                "}\n");

    }

    @Test
    public void testQuotedPropertyAccessError()
    {
        PureCompilationException e = Assert.assertThrows(PureCompilationException.class, () -> compileTestSource("fromString.pure",
                "Class A{name : String[1];}\n" +
                        "function myFunc():A[1]\n" +
                        "{\n" +
                        "    A.all()->filter(a|$a.'first name' == 'ok')->toOne();\n" +
                        "}\n"));
        assertPureException(PureCompilationException.class, "Can't find the property 'first name' in the class A", 4, 26, e);
    }

    @Test
    public void testQuotedPropertyNameInClass()
    {
        // Even a name that would be valid without the quotes is not allowed
        for (String name : new String[] {"'first name'", "'name'", "'it\\'s'", "'::'", "''"})
        {
            PureParserException e = Assert.assertThrows(name, PureParserException.class, () -> compileTestSource("fromString.pure",
                    "Class A\n" +
                            "{\n" +
                            "  other : String[1];\n" +
                            "  " + name + " : String[1];\n" +
                            "}\n"));
            assertPureException(PureParserException.class, "Invalid property name " + name + ": the name of a property in a class or an association cannot be quoted", "fromString.pure", 4, 3, 4, 2 + name.length(), e);
            clearRuntime();
        }
    }

    @Test
    public void testPathSeparatorAsPropertyNameInClass()
    {
        PureParserException e = Assert.assertThrows(PureParserException.class, () -> compileTestSource("fromString.pure",
                "Class A\n" +
                        "{\n" +
                        "  :: : String[1];\n" +
                        "}\n"));
        assertPureException(PureParserException.class, "Invalid property name '::'", "fromString.pure", 3, 3, 3, 4, e);
    }

    @Test
    public void testPathSeparatorAsQualifiedPropertyNameInClass()
    {
        PureParserException e = Assert.assertThrows(PureParserException.class, () -> compileTestSource("fromString.pure",
                "Class A\n" +
                        "{\n" +
                        "  ::() { 'ok' } : String[1];\n" +
                        "}\n"));
        assertPureException(PureParserException.class, "Invalid property name '::'", "fromString.pure", 3, 3, 3, 4, e);
    }
}
