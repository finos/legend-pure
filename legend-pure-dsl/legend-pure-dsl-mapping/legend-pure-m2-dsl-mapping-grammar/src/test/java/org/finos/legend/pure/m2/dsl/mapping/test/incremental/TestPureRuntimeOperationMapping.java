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

package org.finos.legend.pure.m2.dsl.mapping.test.incremental;

import org.eclipse.collections.impl.factory.Lists;
import org.finos.legend.pure.m2.dsl.mapping.test.AbstractPureMappingTestWithCoreCompiled;
import org.finos.legend.pure.m3.tests.RuntimeTestScriptBuilder;
import org.finos.legend.pure.m3.tests.RuntimeVerifier;
import org.junit.After;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

public class TestPureRuntimeOperationMapping extends AbstractPureMappingTestWithCoreCompiled
{
    @BeforeClass
    public static void setUp()
    {
        setUpRuntime();
    }

    @After
    public void cleanRuntime()
    {
        runtime.delete("sourceId.pure");
        runtime.delete("userId.pure");
        runtime.delete("modelCode.pure");
        runtime.delete("mappingCode.pure");
    }

    @Test
    public void testSimpleOperation() throws Exception
    {
        RuntimeVerifier.verifyOperationIsStable(new RuntimeTestScriptBuilder()
                        .createInMemorySource("sourceId.pure", "Class Person{name:String[1];}\n" +
                                "function a():meta::pure::mapping::SetImplementation[*]{[]}\n")
                        .compile(),
                new RuntimeTestScriptBuilder()
                        .createInMemorySource("userId.pure", "" +
                                "###Mapping\n" +
                                "Mapping myMap(\n" +
                                "   Person[ppp]: Operation\n" +
                                "           {\n" +
                                "               a__SetImplementation_MANY_()\n" +
                                "           }\n" +
                                ")\n")
                        .compile()
                        .deleteSource("userId.pure")
                        .compile(),
                runtime, functionExecution, Lists.fixedSize.of());


    }


    @Test
    public void testSimpleOperationReverse() throws Exception
    {
        runtime.createInMemorySource("userId.pure", "Class Person{name:String[1];}\n" +
                "###Mapping\n" +
                "Mapping myMap(\n" +
                "   Person[ppp]: Operation\n" +
                "           {\n" +
                "               a__SetImplementation_MANY_()\n" +
                "           }\n" +
                ")\n"
        );
        runtime.createInMemorySource("sourceId.pure", "function a():meta::pure::mapping::SetImplementation[*]{[]}\n");
        runtime.compile();

        int size = repository.serialize().length;

        for (int i = 0; i < 10; i++)
        {
            runtime.delete("sourceId.pure");
            try
            {
                runtime.compile();
                Assert.fail();
            }
            catch (Exception e)
            {
                Assert.assertEquals("Compilation error at (resource:userId.pure line:6 column:16), \"a__SetImplementation_MANY_ has not been defined!\"", e.getMessage());
            }

            runtime.createInMemorySource("sourceId.pure", "function a():meta::pure::mapping::SetImplementation[*]{[]}\n");
            runtime.compile();
        }

        Assert.assertEquals(size, repository.serialize().length);

    }


    @Test
    public void testSimpleOperationWithParameters() throws Exception
    {
        runtime.createInMemorySource("userId.pure", "Class Person{name:String[1];}\n" +
                "function a():meta::pure::mapping::SetImplementation[*]{[]}\n" +
                "###Mapping\n" +
                "Mapping myMap(\n" +
                "   *Person[op]: Operation\n" +
                "           {\n" +
                "               a__SetImplementation_MANY_(rel1,rel2)\n" +
                "           }\n" +
                "   Person[rel1]: Operation\n" +
                "           {\n" +
                "               a__SetImplementation_MANY_()\n" +
                "           }\n" +
                "   Person[rel2]: Operation\n" +
                "           {\n" +
                "               a__SetImplementation_MANY_()\n" +
                "           }\n" +
                ")\n"
        );
        runtime.compile();
    }


    @Test
    public void testSimpleOperationWithParametersWithError() throws Exception
    {
        runtime.createInMemorySource("userId.pure", "Class Person{name:String[1];}\n" +
                "function a():meta::pure::mapping::SetImplementation[*]{[]}\n" +
                "###Mapping\n" +
                "Mapping myMap(\n" +
                "   Person[op]: Operation\n" +
                "           {\n" +
                "               a__SetImplementation_MANY_(rel1,rel3)\n" +
                "           }\n" +
                "   Person[rel1]: Operation\n" +
                "           {\n" +
                "               a__SetImplementation_MANY_()\n" +
                "           }\n" +
                "   Person[rel2]: Operation\n" +
                "           {\n" +
                "               a__SetImplementation_MANY_()\n" +
                "           }\n" +
                ")\n"
        );
        try
        {
            runtime.compile();
            Assert.fail();
        }
        catch (Exception e)
        {
            Assert.assertEquals("Compilation error at (resource:userId.pure lines:5c4-8c12), \"The SetImplementation 'rel3' can't be found in the mapping 'myMap'\"", e.getMessage());
        }
    }


    @Test
    public void testSimpleOperationWithInclude() throws Exception
    {
        runtime.createInMemorySource("userId.pure", "Class Person{name:String[1];}\n" +
                "function a():meta::pure::mapping::SetImplementation[*]{[]}\n" +
                "###Mapping\n" +
                "Mapping myMapToInclude(\n" +
                "   *Person[rel1]: Operation\n" +
                "           {\n" +
                "               a__SetImplementation_MANY_()\n" +
                "           }\n" +
                "   Person[rel2]: Operation\n" +
                "           {\n" +
                "               a__SetImplementation_MANY_()\n" +
                "           }\n" +
                ")\n" +
                "###Mapping\n" +
                "Mapping myMap(\n" +
                "   include myMapToInclude" +
                "   Person[op]: Operation\n" +
                "           {\n" +
                "               a__SetImplementation_MANY_(rel1,rel2)\n" +
                "           }\n" +
                ")\n"
        );
        runtime.compile();
    }

    @Test
    public void testSimpleOperationWithIncludeDelta() throws Exception
    {
        runtime.createInMemorySource("userId.pure", "Class Person{name:String[1];}\n" +
                "function a():meta::pure::mapping::SetImplementation[*]{[]}\n" + "###Mapping\n" +
                "Mapping myMap(\n" +
                "   include myMapToInclude" +
                "   Person[op]: Operation\n" +
                "           {\n" +
                "               a__SetImplementation_MANY_(rel1,rel2)\n" +
                "           }\n" +
                ")\n");
        String content = "###Mapping\n" +
                "Mapping myMapToInclude(\n" +
                "   *Person[rel1]: Operation\n" +
                "           {\n" +
                "               a__SetImplementation_MANY_()\n" +
                "           }\n" +
                "   Person[rel2]: Operation\n" +
                "           {\n" +
                "               a__SetImplementation_MANY_()\n" +
                "           }\n" +
                ")\n";
        runtime.createInMemorySource("sourceId.pure", content);
        runtime.compile();

        int size = repository.serialize().length;

        for (int i = 0; i < 10; i++)
        {
            runtime.delete("sourceId.pure");
            try
            {
                runtime.compile();
                Assert.fail();
            }
            catch (Exception e)
            {
                Assert.assertEquals("Compilation error at (resource:userId.pure line:5 column:12), \"myMapToInclude has not been defined!\"", e.getMessage());
            }

            runtime.createInMemorySource("sourceId.pure", content);
            runtime.compile();
        }

        Assert.assertEquals(size, repository.serialize().length);
    }

    private static final String MERGE_MODEL = "Class test::SourceFirstName\n" +
            "{\n" +
            "  id : Integer[1];\n" +
            "  firstName : String[1];\n" +
            "}\n" +
            "Class test::SourceLastName\n" +
            "{\n" +
            "  id : Integer[1];\n" +
            "  lastName : String[1];\n" +
            "}\n" +
            "Class test::Person\n" +
            "{\n" +
            "  firstName : String[1];\n" +
            "  lastName : String[1];\n" +
            "}\n";

    private static final String MERGE_FUNCTION = "function test::merge(o:meta::pure::mapping::OperationSetImplementation[1]):meta::pure::mapping::SetImplementation[*]\n" +
            "{\n" +
            "  []\n" +
            "}\n";

    private static final String MERGE_MAPPING = "###Mapping\n" +
            "Mapping test::MergeMapping\n" +
            "(\n" +
            "  *test::Person : Operation\n" +
            "  {\n" +
            "    test::merge_OperationSetImplementation_1__SetImplementation_MANY_([p1,p2],{a:test::SourceFirstName[1], b:test::SourceLastName[1] | $a.id == $b.id})\n" +
            "  }\n" +
            "  test::Person[p1] : Pure\n" +
            "  {\n" +
            "    ~src test::SourceFirstName\n" +
            "    firstName : $src.firstName\n" +
            "  }\n" +
            "  test::Person[p2] : Pure\n" +
            "  {\n" +
            "    ~src test::SourceLastName\n" +
            "    lastName : $src.lastName\n" +
            "  }\n" +
            ")\n";

    @Test
    public void testMergeWhenFunctionChanges()
    {
        verifyMergeIsStable(new RuntimeTestScriptBuilder()
                .updateSource("sourceId.pure", MERGE_FUNCTION.replace("[]\n", "$o.parameters.setImplementation\n"))
                .compile()
                .updateSource("sourceId.pure", MERGE_FUNCTION)
                .compile());
    }

    @Test
    public void testMergeWhenModelChanges()
    {
        verifyMergeIsStable(new RuntimeTestScriptBuilder()
                .updateSource("modelCode.pure", MERGE_MODEL.replace("  lastName : String[1];\n", "  lastName : String[1];\n  middleName : String[0..1];\n"))
                .compile()
                .updateSource("modelCode.pure", MERGE_MODEL)
                .compile());
    }

    @Test
    public void testMergeWhenPropertyUsedInValidationIsRemoved()
    {
        verifyMergeIsStable(new RuntimeTestScriptBuilder()
                .updateSource("modelCode.pure", MERGE_MODEL.replaceFirst("  id : Integer\\[1];\n", ""))
                .compileWithExpectedCompileFailure("Can't find the property 'id' in the class test::SourceFirstName", "mappingCode.pure", 5, 61)
                .updateSource("modelCode.pure", MERGE_MODEL)
                .compile());
    }

    private void verifyMergeIsStable(RuntimeTestScriptBuilder changes)
    {
        RuntimeVerifier.verifyOperationIsStable(new RuntimeTestScriptBuilder()
                        .createInMemorySource("modelCode.pure", MERGE_MODEL)
                        .createInMemorySource("sourceId.pure", MERGE_FUNCTION)
                        .createInMemorySource("mappingCode.pure", MERGE_MAPPING)
                        .compile(),
                changes,
                runtime, functionExecution, Lists.fixedSize.of());
    }
}
