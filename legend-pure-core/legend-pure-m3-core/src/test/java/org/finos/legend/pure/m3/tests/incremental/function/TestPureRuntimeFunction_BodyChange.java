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

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Sets;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.set.MutableSet;
import org.finos.legend.pure.m3.coreinstance.meta.pure.metamodel.function.ConcreteFunctionDefinition;
import org.finos.legend.pure.m3.coreinstance.meta.pure.metamodel.type.generics.GenericType;
import org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiled;
import org.finos.legend.pure.m3.tests.RuntimeTestScriptBuilder;
import org.finos.legend.pure.m3.tests.RuntimeVerifier;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.finos.legend.pure.m4.coreinstance.SourceInformation;
import org.finos.legend.pure.m4.exception.PureCompilationException;
import org.finos.legend.pure.m4.exception.PureException;
import org.junit.After;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * Changes to the body of a function, which do not change what uses the function.
 */
public class TestPureRuntimeFunction_BodyChange extends AbstractPureTestWithCoreCompiled
{
    private static final String SOURCE = "source.pure";
    private static final String USER = "user.pure";

    private static final String USES = "import my::*;\n" +
            "function my::call():String[1]\n" +
            "{\n" +
            "  my::f('a', x:String[1]|$x);\n" +
            "}\n" +
            "function my::ref():Any[*]\n" +
            "{\n" +
            "  my::f_String_1__Function_1__String_1_;\n" +
            "}\n";

    private static final String F = "my::f_String_1__Function_1__String_1_";

    @BeforeClass
    public static void setUp()
    {
        setUpRuntime(getExtra());
    }

    @After
    public void cleanRuntime()
    {
        runtime.delete(USER);
        runtime.delete(SOURCE);
        runtime.compile();
    }

    private static String source(String before, String header, String body)
    {
        return "import my::*;\n" +
                before +
                "Class my::A\n{\n  name : String[1];\n}\n" +
                header + "\n" +
                "{\n" +
                body +
                "}\n" +
                "function my::last():Integer[1]\n{\n  1;\n}\n";
    }

    private static final String HEADER = "function <<doc.deprecated>> {doc.doc = 'text { with a bracket'} my::f(s:String[1], g:Function<{String[1]->String[1]}>[1]):String[1]";
    private static final String BODY_1 = "  $s;\n";
    private static final String BODY_2 = "  let a = ^A(name = $s);\n  let b = [$a, $a]->map(x|$x.name)->toOneMany()->at(0);\n  $g->eval('}' + $b);\n";

    @Test
    public void testUsersAreNotCompiledAgain()
    {
        runtime.createInMemorySource(SOURCE, source("", HEADER, BODY_1));
        runtime.createInMemorySource(USER, USES);
        runtime.compile();

        ConcreteFunctionDefinition<?> function = getFunction(F);
        CoreInstance functionType = functionType(function);
        GenericType callType = resultType("my::call__String_1_");
        GenericType refType = resultType("my::ref__Any_MANY_");

        runtime.modify(SOURCE, source("", HEADER, BODY_2));
        runtime.compile();

        Assert.assertSame(function, getFunction(F));
        Assert.assertSame(functionType, functionType(function));
        Assert.assertEquals(3, function._expressionSequence().size());
        Assert.assertSame(callType, resultType("my::call__String_1_"));
        Assert.assertSame(refType, resultType("my::ref__Any_MANY_"));
        Assert.assertEquals(1, function._applications().size());
        Assert.assertEquals(Lists.mutable.with("my::A", F, "my::last__Integer_1_"), runtime.getSourceById(SOURCE).getNewInstances().collect(org.finos.legend.pure.m3.navigation.PackageableElement.PackageableElement::getUserPathForPackageableElement));
    }

    @Test
    public void testUsersAreCompiledAgainWhenSignatureChanges()
    {
        runtime.createInMemorySource(SOURCE, source("", HEADER, BODY_1));
        runtime.createInMemorySource(USER, USES);
        runtime.compile();

        for (String header : Lists.immutable.with(
                HEADER.replace("s:String", "t:String"),
                HEADER.replace("<<doc.deprecated>> ", ""),
                HEADER.replace("with a", "without a")))
        {
            runtime.modify(SOURCE, source("", HEADER, BODY_1));
            runtime.compile();
            ConcreteFunctionDefinition<?> function = getFunction(F);
            GenericType callType = resultType("my::call__String_1_");

            runtime.modify(SOURCE, source("", header, header.contains("t:String") ? BODY_2.replace("$s", "$t") : BODY_2));
            runtime.compile();
            Assert.assertNotSame(header, function, getFunction(F));
            Assert.assertNotSame(header, callType, resultType("my::call__String_1_"));
        }

        runtime.modify(SOURCE, source("", HEADER.replace("):String[1]", "):Any[1]"), BODY_1));
        Assert.assertThrows(PureCompilationException.class, runtime::compile);
    }

    @Test
    public void testImportsChange()
    {
        String header = "function my::f(s:String[1], g:Function<{String[1]->String[1]}>[1]):String[1]";
        runtime.createInMemorySource(SOURCE, source("", header, BODY_1));
        runtime.createInMemorySource(USER, USES);
        runtime.compile();
        ConcreteFunctionDefinition<?> function = getFunction(F);

        runtime.modify(SOURCE, "import my::other::*;\n" + source("", header, BODY_2));
        runtime.compile();
        Assert.assertNotSame(function, getFunction(F));
    }

    @Test
    public void testFunctionWithConstraint()
    {
        String header = HEADER + "\n[\n  nonEmpty: [$s]->exists(x|$x != '')\n]";
        runtime.createInMemorySource(SOURCE, source("", header, BODY_1));
        runtime.createInMemorySource(USER, USES);
        runtime.compile();
        ConcreteFunctionDefinition<?> function = getFunction(F);

        runtime.modify(SOURCE, source("", header, BODY_2));
        runtime.compile();
        Assert.assertNotSame(function, getFunction(F));
        Assert.assertEquals(3, getFunction(F)._expressionSequence().size());
    }

    @Test
    public void testClassInSignatureChangesToo()
    {
        String header = "function my::f(a:A[1]):A[1]";
        String use = "function my::call(a:my::A[1]):String[1]\n{\n  my::f($a).name;\n}\n";
        runtime.createInMemorySource(SOURCE, source("", header, "  $a;\n"));
        runtime.createInMemorySource(USER, use);
        runtime.compile();

        String newSource = source("", header, "  ^$a(name = 'b');\n");
        runtime.modify(SOURCE, newSource.replace("name : String[1];", "name : String[1];\n  other : String[0..1];"));
        runtime.compile();
        Assert.assertSame(runtime.getCoreInstance("my::A"), resolve(resultType("my::f_A_1__A_1_")));

        runtime.modify(SOURCE, newSource.replace("name : String[1];", "title : String[1];").replace("name = ", "title = "));
        PureCompilationException e = Assert.assertThrows(PureCompilationException.class, runtime::compile);
        assertPureException(PureCompilationException.class, "Can't find the property 'name' in the class my::A", USER, 3, 13, e);

        runtime.modify(SOURCE, newSource);
        runtime.compile();
        Assert.assertSame(runtime.getCoreInstance("my::A"), resolve(resultType("my::f_A_1__A_1_")));
    }

    @Test
    public void testStable()
    {
        RuntimeVerifier.verifyOperationIsStable(
                new RuntimeTestScriptBuilder()
                        .createInMemorySource(SOURCE, source("", HEADER, BODY_1))
                        .createInMemorySource(USER, USES)
                        .compile(),
                new RuntimeTestScriptBuilder()
                        .updateSource(SOURCE, source("", HEADER, BODY_2))
                        .compile()
                        .updateSource(SOURCE, source("// comment\n", HEADER, BODY_2 + BODY_1))
                        .compile()
                        .updateSource(SOURCE, source("", HEADER, BODY_1))
                        .compile(),
                runtime, functionExecution, this.getAdditionalVerifiers());
    }

    @Test
    public void testStableAfterErrors()
    {
        RuntimeVerifier.verifyOperationIsStable(
                new RuntimeTestScriptBuilder()
                        .createInMemorySource(SOURCE, source("", HEADER, BODY_2))
                        .createInMemorySource(USER, USES)
                        .compile(),
                new RuntimeTestScriptBuilder()
                        // error in the changed body
                        .updateSource(SOURCE, source("", HEADER, "  $unknown;\n"))
                        .compileWithExpectedCompileFailure(null, SOURCE, 8, 4)
                        // result does not match the signature
                        .updateSource(SOURCE, source("", HEADER, "  1;\n"))
                        .compileWithExpectedCompileFailure(null, SOURCE, 8, 3)
                        // parser error
                        .updateSource(SOURCE, source("", HEADER, "  let;\n"))
                        .compileWithExpectedParserFailure(null, SOURCE, 8, 6)
                        // error elsewhere in the source
                        .updateSource(SOURCE, source("", HEADER, BODY_1) + "function my::bad():Integer[1]\n{\n  'a';\n}\n")
                        .compileWithExpectedCompileFailure(null, SOURCE, 16, 3)
                        .updateSource(SOURCE, source("", HEADER, BODY_2))
                        .compile(),
                runtime, functionExecution, this.getAdditionalVerifiers());
    }

    @Test
    public void testOldBodyIsRestoredAfterError()
    {
        runtime.createInMemorySource(SOURCE, source("", HEADER, BODY_2));
        runtime.createInMemorySource(USER, USES);
        runtime.compile();
        ConcreteFunctionDefinition<?> function = getFunction(F);
        CoreInstance firstExpression = function._expressionSequence().toList().get(0);
        MutableList<String> positions = positions(function);

        runtime.modify(SOURCE, source("// comment\n", HEADER, "  $unknown;\n"));
        Assert.assertThrows(PureException.class, runtime::compile);
        Assert.assertSame(firstExpression, function._expressionSequence().toList().get(0));

        runtime.modify(SOURCE, source("", HEADER, BODY_2));
        runtime.compile();
        Assert.assertSame(function, getFunction(F));
        Assert.assertSame(firstExpression, function._expressionSequence().toList().get(0));
        Assert.assertEquals(positions, positions(function));
    }

    @Test
    public void testPositionsAreAsInNewCompile()
    {
        runtime.createInMemorySource(SOURCE, source("", HEADER, BODY_1));
        runtime.createInMemorySource(USER, USES);
        runtime.compile();
        ConcreteFunctionDefinition<?> function = getFunction(F);

        for (String before : Lists.immutable.with("", "// comment\n", "// comment\n\n\n\n\n", "\n"))
        {
            for (String body : Lists.immutable.with(BODY_1, BODY_2, "\n" + BODY_1, BODY_2 + BODY_2.replace(" a = ", " c = ").replace(" b = ", " d = ")))
            {
                String source = source(before, HEADER, body);
                runtime.modify(SOURCE, source);
                runtime.compile();
                Assert.assertSame(function, getFunction(F));
                MutableList<String> positions = positions(function);
                MutableList<String> lastPositions = positions(getFunction("my::last__Integer_1_"));

                String otherId = "other.pure";
                runtime.createInMemorySource(otherId, source.replace("my::", "mz::"));
                runtime.compile();
                Assert.assertEquals(positions(getFunction(F.replace("my::", "mz::"))), positions);
                Assert.assertEquals(positions(getFunction("mz::last__Integer_1_")), lastPositions);
                runtime.delete(otherId);
                runtime.compile();
            }
        }
    }

    private static MutableList<String> positions(CoreInstance function)
    {
        MutableList<String> positions = Lists.mutable.empty();
        collectPositions(function, function.getSourceInformation(), "", Sets.mutable.empty(), positions);
        Assert.assertTrue(positions.size() > 5);
        return positions;
    }

    private static void collectPositions(CoreInstance instance, SourceInformation within, String path, MutableSet<CoreInstance> visited, MutableList<String> positions)
    {
        SourceInformation sourceInfo = instance.getSourceInformation();
        if (((sourceInfo == null) || within.subsumes(sourceInfo)) && !(instance instanceof org.finos.legend.pure.m3.coreinstance.Package) && visited.add(instance))
        {
            if (sourceInfo != null)
            {
                positions.add(path + " " + sourceInfo.getStartLine() + ":" + sourceInfo.getStartColumn() + " " + sourceInfo.getLine() + ":" + sourceInfo.getColumn() + " " + sourceInfo.getEndLine() + ":" + sourceInfo.getEndColumn());
            }
            instance.getKeys().toSortedList().forEach(key ->
            {
                // back references depend on the order of compilation
                if (!"referenceUsages".equals(key) && !"applications".equals(key))
                {
                    instance.getValueForMetaPropertyToMany(key).forEach(value -> collectPositions(value, within, path + "/" + key, visited, positions));
                }
            });
        }
    }

    private static ConcreteFunctionDefinition<?> getFunction(String path)
    {
        return (ConcreteFunctionDefinition<?>) runtime.getCoreInstance(path);
    }

    private static CoreInstance functionType(ConcreteFunctionDefinition<?> function)
    {
        return function._classifierGenericType()._typeArguments().getOnly()._rawTypeCoreInstance();
    }

    private static GenericType resultType(String path)
    {
        return getFunction(path)._expressionSequence().getLast()._genericType();
    }

    private static CoreInstance resolve(GenericType genericType)
    {
        return org.finos.legend.pure.m3.navigation.importstub.ImportStub.withImportStubByPass(genericType._rawTypeCoreInstance(), processorSupport);
    }
}
