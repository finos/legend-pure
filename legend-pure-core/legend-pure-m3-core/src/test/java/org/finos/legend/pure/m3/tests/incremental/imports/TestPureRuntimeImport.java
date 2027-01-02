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

package org.finos.legend.pure.m3.tests.incremental.imports;

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.ImmutableList;
import org.eclipse.collections.api.list.ListIterable;
import org.finos.legend.pure.m3.navigation.M3Properties;
import org.finos.legend.pure.m3.navigation.imports.Imports;
import org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiled;
import org.finos.legend.pure.m3.tests.RuntimeTestScriptBuilder;
import org.finos.legend.pure.m3.tests.RuntimeVerifier;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.finos.legend.pure.m4.coreinstance.SourceInformation;
import org.finos.legend.pure.m4.exception.PureCompilationException;
import org.finos.legend.pure.m4.serialization.grammar.antlr.PureParserException;
import org.junit.After;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.regex.Pattern;

public class TestPureRuntimeImport extends AbstractPureTestWithCoreCompiled
{
    private static final String TWO_SECTIONS = "import my::a::*;\n" +
            "\n" +
            "Class my::a::A\n" +
            "{\n" +
            "  next: A[0..1];\n" +
            "}\n" +
            "\n" +
            "###Pure\n" +
            "import my::a::*;\n" +
            "import my::b::*;\n" +
            "\n" +
            "Class my::b::B extends A\n" +
            "{\n" +
            "  a: A[*];\n" +
            "  b: B[0..1];\n" +
            "}\n";

    @BeforeClass
    public static void setUp()
    {
        setUpRuntime(getExtra());
    }

    @After
    public void cleanRuntime()
    {
        runtime.delete("other.pure");
        runtime.delete("userId.pure");
        runtime.delete("sourceId.pure");
        runtime.compile();
    }

    @Test
    public void testPureRuntimeImport_Modify()
    {
        RuntimeVerifier.verifyOperationIsStable(new RuntimeTestScriptBuilder().createInMemorySource("sourceId.pure", "import my::a::*;\n" +
                                "import my::a::b::*;\n" +
                                "function testPkg::test(inputs:meta::pure::metamodel::function::Function<Any>[*]):Any[*]{" +
                                "$inputs->filter(f | $f->genericType().typeArguments->at(0).rawType->toOne()->cast(@FunctionType).returnType.rawType == B)->map(f | $f->cast(@meta::pure::metamodel::function::Function<{->B[1]}>)->eval());" +
                                "}" +
                                "function my::a::b::test():Any[*]{let b = ^B()}")
                        .createInMemorySource("other.pure", "import my::a::*;\n" +
                                "Class my::a::B{}")
                        .compile(),
                new RuntimeTestScriptBuilder()
                        .updateSource("other.pure",
                                "////Comment\n" + "import my::a::*;\n" + "Class my::a::B{}")
                        .compile()
                        .updateSource("other.pure", "import my::a::*;\n" +
                                "Class my::a::B{}")
                        .compile(),
                runtime, functionExecution, this.getAdditionalVerifiers());
    }

    @Test
    public void testPureRuntimeImport_Delete()
    {
        RuntimeVerifier.verifyOperationIsStable(new RuntimeTestScriptBuilder().createInMemorySource("sourceId.pure", "import my::a::*;\n" +
                                "function testPkg::test():Any[*]{let b = ^B()}")
                        .createInMemorySource("other.pure", "import my::a::*;\n" +
                                "Class my::a::B{}")
                        .compile(),
                new RuntimeTestScriptBuilder()
                        .deleteSource("other.pure")
                        .compileWithExpectedCompileFailure("B has not been defined!", "sourceId.pure", 2, 42)
                        .createInMemorySource("other.pure", "import my::a::*;\n" +
                                "Class my::a::B{}")
                        .compile()
                        .updateSource("other.pure", "import my::a::*;\n" +
                                "Class my::a::B{}")
                        .compile(),
                runtime, functionExecution, this.getAdditionalVerifiers());
    }

    @Test
    public void testPureRuntimeImport_Move()
    {
        compileTestSource("other.pure", TWO_SECTIONS);
        CoreInstance classA = runtime.getCoreInstance("my::a::A");
        CoreInstance classB = runtime.getCoreInstance("my::b::B");
        assertPositions(0);

        // the numbers of lines move the imports to where the classes were, and to other places
        StringBuilder comments = new StringBuilder();
        for (int lines = 1; lines <= 16; lines++)
        {
            runtime.modify("other.pure", comments.append("// comment\n") + TWO_SECTIONS);
            runtime.compile();
            assertPositions(lines);

            runtime.modify("other.pure", TWO_SECTIONS);
            runtime.compile();
            assertPositions(0);
        }

        // the classes have not changed, so they are not parsed again
        Assert.assertSame(classA, runtime.getCoreInstance("my::a::A"));
        Assert.assertSame(classB, runtime.getCoreInstance("my::b::B"));
    }

    @Test
    public void testPureRuntimeImport_MoveAfterParserError()
    {
        compileTestSource("other.pure", TWO_SECTIONS);

        StringBuilder comments = new StringBuilder();
        for (int lines = 1; lines <= 16; lines++)
        {
            // the first section is parsed before the error is found
            comments.append("// comment\n");
            runtime.modify("other.pure", comments + TWO_SECTIONS + "Class\n");
            Assert.assertThrows(PureParserException.class, runtime::compile);

            runtime.modify("other.pure", comments + "// another comment\n" + TWO_SECTIONS);
            runtime.compile();
            assertPositions(lines + 1);

            runtime.modify("other.pure", TWO_SECTIONS);
            runtime.compile();
            assertPositions(0);
        }
    }

    @Test
    public void testPureRuntimeImport_OnlyImports()
    {
        String onlyImports = "import my::a::*;\n";
        String classB = "\n" +
                "Class my::c::B extends A\n" +
                "{\n" +
                "}\n";
        compileTestSource("sourceId.pure", "Class my::a::A\n" +
                "{\n" +
                "}\n" +
                "\n" +
                "Class my::b::A\n" +
                "{\n" +
                "}\n");

        // the same imports, with a class
        compileTestSource("other.pure", onlyImports);
        modifyAndCompile("other.pure", onlyImports + classB);
        assertSubType("my::c::B", "my::a::A");

        // different imports
        modifyAndCompile("other.pure", onlyImports);
        modifyAndCompile("other.pure", "import my::b::*;\n");
        modifyAndCompile("other.pure", "import my::b::*;\n" + classB);
        assertSubType("my::c::B", "my::b::A");

        // no imports, so A cannot be found
        modifyAndCompile("other.pure", onlyImports);
        PureCompilationException e = Assert.assertThrows(PureCompilationException.class, () -> modifyAndCompile("other.pure", classB));
        assertPureException(PureCompilationException.class, Pattern.compile("A has not been defined!.*", Pattern.DOTALL), "other.pure", 2, 24, e);

        // delete, and create again
        modifyAndCompile("other.pure", onlyImports);
        runtime.delete("other.pure");
        runtime.compile();
        Assert.assertEquals(Lists.fixedSize.empty(), Imports.getImportGroupsForSource("other.pure", processorSupport));
        compileTestSource("other.pure", "import my::b::*;\n" + classB);
        assertSubType("my::c::B", "my::b::A");
    }

    @Test
    public void testPureRuntimeImport_OnlyComment()
    {
        compileTestSource("sourceId.pure", "Class my::a::A\n" +
                "{\n" +
                "}\n");

        // there is an import group even if there are no imports
        compileTestSource("other.pure", "// comment\n");
        modifyAndCompile("other.pure", "// comment\n" +
                "import my::a::*;\n" +
                "\n" +
                "Class my::b::B extends A\n" +
                "{\n" +
                "}\n");
        assertSubType("my::b::B", "my::a::A");
    }

    private void modifyAndCompile(String sourceId, String code)
    {
        runtime.modify(sourceId, code);
        runtime.compile();
    }

    private void assertSubType(String subTypePath, String superTypePath)
    {
        Assert.assertTrue(subTypePath + " should extend " + superTypePath, processorSupport.type_subTypeOf(runtime.getCoreInstance(subTypePath), runtime.getCoreInstance(superTypePath)));
    }

    private void assertPositions(int lines)
    {
        CoreInstance importGroup1 = runtime.getCoreInstance("system::imports::import_other_pure_1");
        CoreInstance importGroup2 = runtime.getCoreInstance("system::imports::import_other_pure_2");
        ListIterable<? extends CoreInstance> imports1 = importGroup1.getValueForMetaPropertyToMany(M3Properties.imports);
        ListIterable<? extends CoreInstance> imports2 = importGroup2.getValueForMetaPropertyToMany(M3Properties.imports);
        CoreInstance classA = runtime.getCoreInstance("my::a::A");
        CoreInstance classB = runtime.getCoreInstance("my::b::B");

        ImmutableList<SourceInformation> expected = Lists.immutable.with(
                newSourceInformation(lines, 1, 1, 1, 1, 1, 15),
                newSourceInformation(lines, 1, 1, 1, 8, 1, 15),
                newSourceInformation(lines, 3, 1, 3, 14, 6, 1),
                newSourceInformation(lines, 9, 1, 9, 1, 10, 15),
                newSourceInformation(lines, 9, 1, 9, 8, 9, 15),
                newSourceInformation(lines, 10, 1, 10, 8, 10, 15),
                newSourceInformation(lines, 12, 1, 12, 14, 16, 1));
        ImmutableList<CoreInstance> instances = Lists.immutable.with(importGroup1, imports1.getOnly(), classA, importGroup2, imports2.get(0), imports2.get(1), classB);
        Assert.assertEquals("moved by " + lines, expected, instances.collect(CoreInstance::getSourceInformation));
    }

    private static SourceInformation newSourceInformation(int lines, int startLine, int startColumn, int line, int column, int endLine, int endColumn)
    {
        return new SourceInformation("other.pure", startLine + lines, startColumn, line + lines, column, endLine + lines, endColumn);
    }
}
