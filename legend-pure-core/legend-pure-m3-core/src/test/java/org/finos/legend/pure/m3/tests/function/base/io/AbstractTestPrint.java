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

package org.finos.legend.pure.m3.tests.function.base.io;

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.impl.tuple.Tuples;
import org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiled;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

public abstract class AbstractTestPrint extends AbstractPureTestWithCoreCompiled
{
    @After
    public void cleanRuntime()
    {
        runtime.delete("fromString.pure");
        runtime.compile();
    }

    @Test
    public void testPrint()
    {
        compileTestSource("fromString.pure","function testPrint():Nil[0]\n" +
                "{\n" +
                "    print('Hello World', 1);\n" +
                "}\n");
        this.execute("testPrint():Nil[0]");
        Assert.assertEquals("'Hello World'", functionExecution.getConsole().getLine(0));
    }

    @Test
    public void testArrowWithAFunctionWithNoParameters()
    {
        compileTestSource("fromString.pure","function testArrowWithFunctionNoParameters():Nil[0]\n" +
                "{\n" +
                "    'a'->print(1);\n" +
                "}\n");
        this.execute("testArrowWithFunctionNoParameters():Nil[0]");
        Assert.assertEquals("'a'", functionExecution.getConsole().getLine(0));
    }

    @Test
    public void testPrintInteger()
    {
        compileTestSource("fromString.pure","function testPrintInteger():Nil[0]\n" +
                "{\n" +
                "    print(123, 1);\n" +
                "}\n");
        this.execute("testPrintInteger():Nil[0]");
        Assert.assertEquals("123", functionExecution.getConsole().getLine(0));
    }

    @Test
    public void testPrintFloat()
    {
        compileTestSource("fromString.pure","function testPrintFloat():Nil[0]\n" +
                "{\n" +
                "    print(123.456, 1);\n" +
                "}\n");
        this.execute("testPrintFloat():Nil[0]");
        Assert.assertEquals("123.456", functionExecution.getConsole().getLine(0));
    }

    @Test
    public void testPrintDecimal()
    {
        compileTestSource("fromString.pure","function testPrintDecimal():Nil[0]\n" +
                "{\n" +
                "    print(123.450d, 1);\n" +
                "}\n");
        this.execute("testPrintDecimal():Nil[0]");
        Assert.assertEquals("123.450", functionExecution.getConsole().getLine(0));
    }

    @Test
    public void testPrintDecimalWithExponent()
    {
        assertPrints("1E3", "1e3d");
        assertPrints("-15E2", "-1.5e3d");
        assertPrints("15E2", "-(-1.5e3d)");
        assertPrints("0E5", "0e5d");
        assertPrints("1000", "1000d");
        assertPrints("0.0000000001", "1e-10d");
        assertPrints("0.0000000", "0e-7d");
        assertPrints("1E2147483648", "1e2147483648d");
        assertPrints("[\n   1E3\n   7.50\n   0.0000000001\n]", "[1e3d, 7.50d, 1e-10d]");
        assertPrints("12E2", "1234d->round(-2)");
        assertPrints("3E3", "1e3d + 2e3d");
        assertPrints("3E3", "5e3d - 2e3d");
        assertPrints("1001", "1e3d + 1d");
    }

    @Test
    public void testPrintFloatWithExponent()
    {
        assertPrints("10000000000.0", "1.0e10");
        assertPrints("0.0000000001", "1.0e-10");
        assertPrints("0.0", "-0.0");
        assertPrints("[\n   10000000000.0\n   0.0000000001\n]", "[1.0e10, 1.0e-10]");
    }

    @Test
    public void testPrintStrictTime()
    {
        assertPrints("10:20:30", "%10:20:30");
        assertPrints("[\n   10:20\n   10:20:30.123\n]", "[%10:20, %10:20:30.123]");
    }

    @Test
    public void testPrintEmpty()
    {
        assertPrints("[]", "[]");
        assertPrints("[]", "[1, 2]->filter(x | $x > 2)");
    }

    @Test
    public void testPrintStringsWithNewlines()
    {
        assertPrints("'a\nb'", "'a\\nb'");
        assertPrints("[\n   'a\n   b'\n   'c'\n   \n]", "['a\\nb', 'c', '']");
    }

    @Test
    public void testPrintQuantity()
    {
        runtime.createInMemoryAndCompile(Tuples.pair("measure.pure", "Measure test::Mass\n" +
                "{\n" +
                "    *Gram: x -> $x;\n" +
                "    Kilogram: x -> $x * 1000;\n" +
                "}\n"));
        try
        {
            assertPrints("5 Kilogram", "5 test::Mass~Kilogram");
            assertPrints("1E3 Kilogram", "1e3d test::Mass~Kilogram");
            assertPrints("10000000000.0 Gram", "1.0e10 test::Mass~Gram");
            assertPrints("[\n   1E3 Kilogram\n   7.50 Gram\n]", "[1e3d test::Mass~Kilogram, 7.50d test::Mass~Gram]");
            assertPrints("[\n   2 Gram\n   3 Gram\n]", "[2 test::Mass~Gram, 3 test::Mass~Gram]->map(q | $q)");
        }
        finally
        {
            runtime.delete("measure.pure");
            runtime.compile();
        }
    }

    @Test
    public void testPrintEnumCollection()
    {
        runtime.createInMemoryAndCompile(Tuples.pair("enum.pure", "Enum test::Letter\n" +
                "{\n" +
                "    X, Y\n" +
                "}\n"));
        try
        {
            assertPrints("[\n" +
                    "   X instance Letter\n" +
                    "       name(Property):\n" +
                    "           X instance String\n" +
                    "   Y instance Letter\n" +
                    "       name(Property):\n" +
                    "           Y instance String\n" +
                    "]", "[test::Letter.X, test::Letter.Y]");
        }
        finally
        {
            runtime.delete("enum.pure");
            runtime.compile();
        }
    }

    @Test
    public void testPrintObjectWithDecimals()
    {
        compileTestSource("fromString.pure", "Class A\n" +
                "{\n" +
                "    values : Decimal[*];\n" +
                "}\n" +
                "\n" +
                "function test():Nil[0]\n" +
                "{\n" +
                "    print(^A(values=[1e3d, 7.50d, 1e-10d]), 1);\n" +
                "}\n");
        this.execute("test():Nil[0]");
        String printed = functionExecution.getConsole().getLine(0);
        String expected = "    values(Property):\n" +
                "        1E3 instance Decimal\n" +
                "        7.50 instance Decimal\n" +
                "        0.0000000001 instance Decimal";
        Assert.assertTrue(printed, printed.contains(expected));
    }

    @Test
    public void testOutputWriterDecimals()
    {
        assertWrites("7.50", "7.50d");
        assertWrites("1000", "1000d");
        assertWrites("1000", "1e3d");
        assertWrites("-1500", "-1.5e3d");
        assertWrites("10007.50", "[1e3d, 7.50d]");
    }

    private void assertWrites(String expected, String expression)
    {
        compileTestSource("fromString.pure", "function test():Any[*]\n" +
                "{\n" +
                "    " + expression + ";\n" +
                "}\n");
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        functionExecution.start(runtime.getFunction("test():Any[*]"), Lists.immutable.empty(), stream, functionExecution.newOutputWriter());
        Assert.assertEquals(expression, expected, new String(stream.toByteArray(), StandardCharsets.UTF_8));
        cleanRuntime();
    }

    private void assertPrints(String expected, String expression)
    {
        compileTestSource("fromString.pure", "function test():Nil[0]\n" +
                "{\n" +
                "    print(" + expression + ", 1);\n" +
                "}\n");
        this.execute("test():Nil[0]");
        Assert.assertEquals(expression, expected, functionExecution.getConsole().getLine(0));
        cleanRuntime();
    }

    @Test
    public void testPrintDate()
    {
        compileTestSource("fromString.pure","function testPrintDate():Nil[0]\n" +
                "{\n" +
                "    print(%2016-07-08, 1);\n" +
                "}\n");
        this.execute("testPrintDate():Nil[0]");
        Assert.assertEquals("2016-07-08", functionExecution.getConsole().getLine(0));
    }

    @Test
    public void testPrintBoolean()
    {
        compileTestSource("fromString.pure","function testPrintBoolean():Nil[0]\n" +
                "{\n" +
                "    print(true, 1);\n" +
                "}\n");
        this.execute("testPrintBoolean():Nil[0]");
        Assert.assertEquals("true", functionExecution.getConsole().getLine(0));
    }

    @Test
    public void testPrintIntegerCollection()
    {
        compileTestSource("fromString.pure","function testPrintIntegerCollection():Nil[0]\n" +
                "{\n" +
                "    print([1, 2, 3], 1);\n" +
                "}\n");
        this.execute("testPrintIntegerCollection():Nil[0]");
        Assert.assertEquals("[\n" +
                "   1\n" +
                "   2\n" +
                "   3\n" +
                "]", functionExecution.getConsole().getLine(0));
    }

    @Test
    public void testPrintFloatCollection()
    {
        compileTestSource("fromString.pure","function testPrintFloatCollection():Nil[0]\n" +
                "{\n" +
                "    print([1.0, 2.5, 3.0], 1);\n" +
                "}\n");
        this.execute("testPrintFloatCollection():Nil[0]");
        Assert.assertEquals("[\n" +
                "   1.0\n" +
                "   2.5\n" +
                "   3.0\n" +
                "]", functionExecution.getConsole().getLine(0));
    }

    @Test
    public void testPrintDateCollection()
    {
        compileTestSource("fromString.pure","function testPrintDateCollection():Nil[0]\n" +
                "{\n" +
                "    print([%1973-11-13T23:09:11, %2016-07-08], 1);\n" +
                "}\n");
        this.execute("testPrintDateCollection():Nil[0]");
        Assert.assertEquals("[\n" +
                "   1973-11-13T23:09:11+0000\n" +
                "   2016-07-08\n" +
                "]", functionExecution.getConsole().getLine(0));
    }

    @Test
    public void testPrintStringCollection()
    {
        compileTestSource("fromString.pure","function testPrintStringCollection():Nil[0]\n" +
                "{\n" +
                "    print(['testString', '2.5', '%2016-07-08'], 1);\n" +
                "}\n");
        this.execute("testPrintStringCollection():Nil[0]");
        Assert.assertEquals("[\n" +
                "   'testString'\n" +
                "   '2.5'\n" +
                "   '%2016-07-08'\n" +
                "]", functionExecution.getConsole().getLine(0));
    }

    @Test
    public void testPrintMixedCollection()
    {
        compileTestSource("fromString.pure","function testPrintMixedCollection():Nil[0]\n" +
                "{\n" +
                "    print([1, 2.5, 'testString', %2016-07-08], 1);\n" +
                "}\n");
        this.execute("testPrintMixedCollection():Nil[0]");
        Assert.assertEquals("[\n" +
                "   1\n" +
                "   2.5\n" +
                "   'testString'\n" +
                "   2016-07-08\n" +
                "]", functionExecution.getConsole().getLine(0));
    }

    @Test
    public void testFunction()
    {
        compileTestSource("fromString.pure",
                "function tst():String[1]{let c = 'a'+'b'; $c+'c';}\n" +
                        "\n" +
                        "function test():Nil[0]\n" +
                        "{\n" +
                        "   print(tst__String_1_,2);\n" +
                        "}\n");
        this.compileAndExecute("test():Nil[0]");
        Assert.assertEquals("tst__String_1_ instance ConcreteFunctionDefinition\n" +
                "    classifierGenericType(Property):\n" +
                "        Anonymous_StripedId instance GenericType\n" +
                "            rawType(Property):\n" +
                "                [X] ConcreteFunctionDefinition instance Class\n" +
                "            typeArguments(Property):\n" +
                "                Anonymous_StripedId instance GenericType\n" +
                "                    rawType(Property):\n" +
                "                        [>2] Anonymous_StripedId instance FunctionType\n" +
                "    expressionSequence(Property):\n" +
                "        Anonymous_StripedId instance SimpleFunctionExpression\n" +
                "            func(Property):\n" +
                "                [X] letFunction_String_1__T_m__T_m_ instance NativeFunction\n" +
                "            functionName(Property):\n" +
                "                letFunction instance String\n" +
                "            genericType(Property):\n" +
                "                Anonymous_StripedId instance InferredGenericType\n" +
                "                    rawType(Property):\n" +
                "                        [X] String instance PrimitiveType\n" +
                "            importGroup(Property):\n" +
                "                [X] import_fromString_pure_1 instance ImportGroup\n" +
                "            multiplicity(Property):\n" +
                "                [X] PureOne instance PackageableMultiplicity\n" +
                "            parametersValues(Property):\n" +
                "                Anonymous_StripedId instance InstanceValue\n" +
                "                    genericType(Property):\n" +
                "                        [>2] Anonymous_StripedId instance GenericType\n" +
                "                    multiplicity(Property):\n" +
                "                        [X] PureOne instance PackageableMultiplicity\n" +
                "                    usageContext(Property):\n" +
                "                        [>2] Anonymous_StripedId instance ParameterValueSpecificationContext\n" +
                "                    values(Property):\n" +
                "                        [>2] c instance String\n" +
                "                Anonymous_StripedId instance SimpleFunctionExpression\n" +
                "                    func(Property):\n" +
                "                        [X] plus_String_MANY__String_1_ instance ConcreteFunctionDefinition\n" +
                "                    functionName(Property):\n" +
                "                        [>2] plus instance String\n" +
                "                    genericType(Property):\n" +
                "                        [>2] Anonymous_StripedId instance InferredGenericType\n" +
                "                    importGroup(Property):\n" +
                "                        [X] import_fromString_pure_1 instance ImportGroup\n" +
                "                    multiplicity(Property):\n" +
                "                        [X] PureOne instance PackageableMultiplicity\n" +
                "                    parametersValues(Property):\n" +
                "                        [>2] Anonymous_StripedId instance InstanceValue\n" +
                "                    usageContext(Property):\n" +
                "                        [>2] Anonymous_StripedId instance ParameterValueSpecificationContext\n" +
                "            usageContext(Property):\n" +
                "                Anonymous_StripedId instance ExpressionSequenceValueSpecificationContext\n" +
                "                    functionDefinition(Property):\n" +
                "                        [X] tst__String_1_ instance ConcreteFunctionDefinition\n" +
                "                    offset(Property):\n" +
                "                        [>2] 0 instance Integer\n" +
                "        Anonymous_StripedId instance SimpleFunctionExpression\n" +
                "            func(Property):\n" +
                "                [X] plus_String_MANY__String_1_ instance ConcreteFunctionDefinition\n" +
                "            functionName(Property):\n" +
                "                plus instance String\n" +
                "            genericType(Property):\n" +
                "                Anonymous_StripedId instance InferredGenericType\n" +
                "                    rawType(Property):\n" +
                "                        [X] String instance PrimitiveType\n" +
                "            importGroup(Property):\n" +
                "                [X] import_fromString_pure_1 instance ImportGroup\n" +
                "            multiplicity(Property):\n" +
                "                [X] PureOne instance PackageableMultiplicity\n" +
                "            parametersValues(Property):\n" +
                "                Anonymous_StripedId instance InstanceValue\n" +
                "                    genericType(Property):\n" +
                "                        [>2] Anonymous_StripedId instance GenericType\n" +
                "                    multiplicity(Property):\n" +
                "                        [>2] Anonymous_StripedId instance Multiplicity\n" +
                "                    usageContext(Property):\n" +
                "                        [>2] Anonymous_StripedId instance ParameterValueSpecificationContext\n" +
                "                    values(Property):\n" +
                "                        [>2] Anonymous_StripedId instance VariableExpression\n" +
                "                        [>2] Anonymous_StripedId instance InstanceValue\n" +
                "            usageContext(Property):\n" +
                "                Anonymous_StripedId instance ExpressionSequenceValueSpecificationContext\n" +
                "                    functionDefinition(Property):\n" +
                "                        [X] tst__String_1_ instance ConcreteFunctionDefinition\n" +
                "                    offset(Property):\n" +
                "                        [>2] 1 instance Integer\n" +
                "    functionName(Property):\n" +
                "        tst instance String\n" +
                "    name(Property):\n" +
                "        tst__String_1_ instance String\n" +
                "    package(Property):\n" +
                "        [X] Root instance Package\n" +
                "    referenceUsages(Property):\n" +
                "        Anonymous_StripedId instance ReferenceUsage\n" +
                "            offset(Property):\n" +
                "                0 instance Integer\n" +
                "            owner(Property):\n" +
                "                Anonymous_StripedId instance InstanceValue\n" +
                "                    genericType(Property):\n" +
                "                        [>2] Anonymous_StripedId instance GenericType\n" +
                "                    multiplicity(Property):\n" +
                "                        [X] PureOne instance PackageableMultiplicity\n" +
                "                    usageContext(Property):\n" +
                "                        [>2] Anonymous_StripedId instance ParameterValueSpecificationContext\n" +
                "                    values(Property):\n" +
                "                        [~>] tst__String_1_ instance ConcreteFunctionDefinition\n" +
                "            propertyName(Property):\n" +
                "                values instance String", functionExecution.getConsole().getLine(0));
    }

    @Test
    public void testPrintObj()
    {
        compileTestSource("fromString.pure","Class A\n" +
                "{\n" +
                "    test : String[1];\n" +
                "    test2 : String[1];\n" +
                "}\n" +
                "\n" +
                "function test():Nil[0]\n" +
                "{\n" +
                "   print(A,0);\n" +
                "}\n");
        this.compileAndExecute("test():Nil[0]");
        Assert.assertEquals("A instance Class\n" +
                "    classifierGenericType(Property):\n" +
                "        [>0] Anonymous_StripedId instance GenericType\n" +
                "    generalizations(Property):\n" +
                "        [>0] Anonymous_StripedId instance Generalization\n" +
                "    name(Property):\n" +
                "        [>0] A instance String\n" +
                "    package(Property):\n" +
                "        [X] Root instance Package\n" +
                "    properties(Property):\n" +
                "        [>0] test instance Property\n" +
                "        [>0] test2 instance Property\n" +
                "    referenceUsages(Property):\n" +
                "        [>0] Anonymous_StripedId instance ReferenceUsage\n" +
                "        [>0] Anonymous_StripedId instance ReferenceUsage\n" +
                "        [>0] Anonymous_StripedId instance ReferenceUsage", functionExecution.getConsole().getLine(0));
    }
}
