// Copyright 2021 Goldman Sachs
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

package org.finos.legend.pure.m2.relational;

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.impl.test.Verify;
import org.finos.legend.pure.m2.dsl.mapping.M2MappingProperties;
import org.finos.legend.pure.m3.coreinstance.meta.pure.mapping.AssociationImplementation;
import org.finos.legend.pure.m3.coreinstance.meta.pure.mapping.InstanceSetImplementation;
import org.finos.legend.pure.m3.coreinstance.meta.pure.mapping.Mapping;
import org.finos.legend.pure.m3.coreinstance.meta.relational.mapping.RootRelationalInstanceSetImplementation;
import org.finos.legend.pure.m3.coreinstance.meta.relational.metamodel.TableAliasColumn;
import org.finos.legend.pure.m3.navigation.Instance;
import org.finos.legend.pure.m3.navigation.M3Properties;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.finos.legend.pure.m4.exception.PureCompilationException;
import org.finos.legend.pure.m4.serialization.grammar.antlr.PureParserException;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.util.regex.Pattern;

public class TestMappingGrammar extends AbstractPureRelationalTestWithCoreCompiled
{
    RelationalGraphWalker graphWalker;

    @Before
    public void setUpRelational()
    {
        this.graphWalker = new RelationalGraphWalker(runtime, processorSupport);
    }


    @Test
    public void testColumnWithNoTable()
    {
        compileTestSource("model.pure",
                "Class Firm\n" +
                        "{\n" +
                        "  legalName : String[1];\n" +
                        "}");
        compileTestSource("store.pure",
                "###Relational\n" +
                        "Database FirmDb\n" +
                        "(\n" +
                        "  Table FirmTable (legal_name VARCHAR(200))\n" +
                        ")");
        try
        {
            compileTestSource("mapping.pure",
                    "###Mapping\n" +
                            "Mapping FirmMapping\n" +
                            "(\n" +
                            "  Firm : Relational\n" +
                            "         {\n" +
                            "            legalName : legal_name\n" +
                            "         }\n" +
                            ")");
            Assert.fail("Expected a parser error");
        }
        catch (Exception e)
        {
            assertPureException(PureParserException.class, "Missing table or alias for column: legal_name", "mapping.pure", 6, 25, 6, 25, 6, 34, e);
        }
    }

    @Test
    public void testCombinationOfDistinctWithEmbeddedPropertyMappings()
    {
        compileTestSource("model.pure",
                "Class Firm\n" +
                        "{\n" +
                        "  legalName : String[1];\n" +
                        "  details : FirmDetails[0..1];\n" +
                        "}\n" +
                        "Class FirmDetails\n" +
                        "{\n" +
                        "  taxLocation : String[1];\n" +
                        "  extraDetails : FirmExtraDetails[1];\n" +
                        "}" +
                        "Class FirmExtraDetails\n" +
                        "{\n" +
                        "  employeeCount : Integer[1];\n" +
                        "  taxLocation : String[1];\n" +
                        "}");

        compileTestSource("store.pure",
                "###Relational\n" +
                        "Database FirmDb\n" +
                        "(\n" +
                        "  Table FirmTable (legal_name VARCHAR(200) PRIMARY KEY, tax_location VARCHAR(100), employee_count INTEGER)\n" +
                        ")");

        compileTestSource("mapping.pure",
                "###Mapping\n" +
                        "Mapping FirmMapping\n" +
                        "(\n" +
                        "  Firm : Relational\n" +
                        "         {\n" +
                        "            ~distinct\n" +
                        "            scope([FirmDb]FirmTable)\n" +
                        "            (\n" +
                        "               legalName : legal_name,\n" +
                        "               details(taxLocation : tax_location, extraDetails(employeeCount : employee_count, taxLocation : tax_location))\n" +
                        "            )\n" +
                        "         }\n" +
                        ")");
        CoreInstance mapping = this.graphWalker.getMapping("FirmMapping");
        CoreInstance firmSetImpl = mapping.getValueForMetaPropertyToMany(M2MappingProperties.classMappings).getFirst();
        ListIterable<? extends CoreInstance> primaryKeys = firmSetImpl.getValueForMetaPropertyToMany(M2RelationalProperties.primaryKey);
        Assert.assertEquals(3, primaryKeys.size());
        Assert.assertFalse(primaryKeys.contains(null));
    }

    @Test
    public void testOrderOfPrimaryKeyWithDistinct()
    {
        // the primary key follows the order of the property mappings, not that of the properties or the columns
        compileTestSource("model.pure",
                "Class test::A\n" +
                        "{\n" +
                        "  a : String[1];\n" +
                        "  b : String[1];\n" +
                        "  c : String[1];\n" +
                        "  d : String[1];\n" +
                        "  e : test::E[1];\n" +
                        "  f : String[1];\n" +
                        "}\n" +
                        "\n" +
                        "Class test::E\n" +
                        "{\n" +
                        "  g : String[1];\n" +
                        "  h : String[1];\n" +
                        "  i : String[1];\n" +
                        "}\n");
        compileTestSource("store.pure",
                "###Relational\n" +
                        "Database test::db\n" +
                        "(\n" +
                        "  Table T (c1 VARCHAR(10) PRIMARY KEY, c2 VARCHAR(10), c3 VARCHAR(10), c4 VARCHAR(10), c5 VARCHAR(10), c6 VARCHAR(10), c7 VARCHAR(10))\n" +
                        ")\n");
        compileTestSource("mapping.pure",
                "###Mapping\n" +
                        "Mapping test::M\n" +
                        "(\n" +
                        "  test::A : Relational\n" +
                        "  {\n" +
                        "    ~distinct\n" +
                        "    scope([test::db]T)\n" +
                        "    (\n" +
                        "      d : c6,\n" +
                        "      a : c3,\n" +
                        "      e (i : c7, g : c3, h : c1),\n" +
                        "      f : c5,\n" +
                        "      c : c6,\n" +
                        "      b : c2\n" +
                        "    )\n" +
                        "  }\n" +
                        ")\n");
        RootRelationalInstanceSetImplementation classMapping = (RootRelationalInstanceSetImplementation) ((Mapping) runtime.getCoreInstance("test::M"))._classMappings().detect(cm -> "test_A".equals(cm._id()));
        Assert.assertEquals(
                Lists.fixedSize.with("c6", "c3", "c7", "c1", "c5", "c2"),
                classMapping._primaryKey().collect(pk -> ((TableAliasColumn) pk)._column()._name(), Lists.mutable.empty()));
    }

    @Test
    public void testOrderOfStores()
    {
        // stores are in the order of the property mappings, with that of the main table last
        int[] order = {4, 2, 7, 1, 6, 3, 5};
        StringBuilder model = new StringBuilder("Class test::A\n{\n");
        StringBuilder stores = new StringBuilder("###Relational\nDatabase test::db0\n(\n  Table T0 (id INT PRIMARY KEY)\n)\n");
        StringBuilder classMapping = new StringBuilder("  test::A[a] : Relational\n  {\n    ~mainTable [test::db0]T0\n    id : [test::db0]T0.id");
        StringBuilder otherClassMappings = new StringBuilder();
        StringBuilder associationMapping = new StringBuilder();
        for (int i : order)
        {
            model.append("  p").append(i).append(" : String[1];\n");
            stores.append("###Relational\nDatabase test::db").append(i).append("\n(\n  include test::db0\n")
                    .append("  Table T").append(i).append(" (id INT PRIMARY KEY, name VARCHAR(10))\n")
                    .append("  Join J").append(i).append("(T0.id = T").append(i).append(".id)\n)\n");
            classMapping.append(",\n    p").append(i).append(" : [test::db").append(i).append("]@J").append(i).append(" | T").append(i).append(".name");
            otherClassMappings.append((i == order[0]) ? "  *" : "  ").append("test::B[b").append(i).append("] : Relational\n  {\n    name : [test::db").append(i).append("]T").append(i).append(".name\n  }\n");
            associationMapping.append((associationMapping.length() == 0) ? "" : ",\n")
                    .append("      b[a, b").append(i).append("] : [test::db").append(i).append("]@J").append(i);
        }
        model.append("  id : Integer[1];\n}\n\nClass test::B\n{\n  name : String[1];\n}\n\nAssociation test::A_B\n{\n  a : test::A[*];\n  b : test::B[*];\n}\n");
        compileTestSource("model.pure", model.toString());
        compileTestSource("store.pure", stores.toString());
        compileTestSource("mapping.pure",
                "###Mapping\n" +
                        "Mapping test::M\n" +
                        "(\n" +
                        classMapping + "\n  }\n" +
                        otherClassMappings +
                        "  test::A_B : Relational\n" +
                        "  {\n" +
                        "    AssociationMapping\n" +
                        "    (\n" +
                        associationMapping + "\n" +
                        "    )\n" +
                        "  }\n" +
                        ")\n");
        Mapping mapping = (Mapping) runtime.getCoreInstance("test::M");
        MutableList<String> expected = Lists.mutable.with("db4", "db2", "db7", "db1", "db6", "db3", "db5");
        AssociationImplementation associationImplementation = mapping._associationMappings().getOnly();
        Assert.assertEquals(expected, associationImplementation._stores().collect(CoreInstance::getName, Lists.mutable.empty()));
        InstanceSetImplementation classImplementation = (InstanceSetImplementation) mapping._classMappings().detect(cm -> "a".equals(cm._id()));
        Assert.assertEquals(expected.with("db0"), classImplementation._stores().collect(CoreInstance::getName, Lists.mutable.empty()));
    }

    @Test
    public void testMappingWithIncludeError() throws Exception
    {
        compileTestSource("model.pure",
                "Class Person\n" +
                        "{\n" +
                        "  name:String[1];\n" +
                        "  firm:Firm[1];\n" +
                        "}\n" +
                        "Class Firm\n" +
                        "{\n" +
                        "  name:String[1];\n" +
                        "}");
        compileTestSource("store.pure",
                "###Relational\n" +
                        "Database subDb\n" +
                        "(\n" +
                        "  Table personTb(name VARCHAR(200), firm VARCHAR(200))\n" +
                        "  Table firmTb(name VARCHAR(200))\n" +
                        ")\n" +
                        "###Relational\n" +
                        "Database db\n" +
                        "(\n" +
                        "  include subDb\n" +
                        ")");
        try
        {
            compileTestSource("mapping.pure",
                    "###Mapping\n" +
                            "Mapping myMap\n" +
                            "(\n" +
                            "    Firm[m1]: Relational\n" +
                            "              {\n" +
                            "                 name : [db]firmTb.name\n" +
                            "              }\n" +
                            "    Firm[m2]: Relational\n" +
                            "              {\n" +
                            "                 name : [db]firmTb.name\n" +
                            "              }\n" +
                            ")\n");
            Assert.fail("Expected compile error");
        }
        catch (Exception e)
        {
            assertPureException(PureCompilationException.class, "The class 'Firm' is mapped by 2 set implementations and has 0 roots. There should be exactly one root set implementation for the class, and it should be marked with a '*'.", "mapping.pure", 2, 9, e);
        }
    }


    @Test
    public void testMappingWithIncludeErrorTooMany() throws Exception
    {
        compileTestSource("model.pure",
                "Class Person\n" +
                        "{\n" +
                        "  name:String[1];\n" +
                        "  firm:Firm[1];\n" +
                        "}\n" +
                        "Class Firm\n" +
                        "{\n" +
                        "  name:String[1];\n" +
                        "}");
        compileTestSource("store.pure",
                "###Relational\n" +
                        "Database subDb\n" +
                        "(\n" +
                        "  Table personTb(name VARCHAR(200), firm VARCHAR(200))\n" +
                        "  Table firmTb(name VARCHAR(200))\n" +
                        ")\n" +
                        "###Relational\n" +
                        "Database db\n" +
                        "(\n" +
                        "  include subDb\n" +
                        ")");
        try
        {
            compileTestSource("mapping.pure",
                    "###Mapping\n" +
                            "Mapping myMap\n" +
                            "(\n" +
                            "    *Firm[m1]: Relational\n" +
                            "               {\n" +
                            "                  name : [db]firmTb.name\n" +
                            "               }\n" +
                            "    *Firm[m2]: Relational\n" +
                            "               {\n" +
                            "                  name : [db]firmTb.name\n" +
                            "               }\n" +
                            ")\n");
            Assert.fail("Expected compile error");
        }
        catch (Exception e)
        {
            assertPureException(PureCompilationException.class, "The class 'Firm' is mapped by 2 set implementations and has 2 roots. There should be exactly one root set implementation for the class, and it should be marked with a '*'.", "mapping.pure", 2, 9, e);
        }
    }

    @Test
    public void testMappingDataTypeShouldNotMapToJoinError() throws Exception
    {
        compileTestSource("model.pure",
                "Class Person\n" +
                        "{" +
                        "   bla : String[1];\n" +
                        "   name : String[1];\n" +
                        "}\n");
        compileTestSource("store.pure",
                "###Relational\n" +
                        "Database db\n" +
                        "(\n" +
                        "   Table personTb(name VARCHAR(200),firm VARCHAR(200))\n" +
                        "   Table firmTb(name VARCHAR(200))\n" +
                        "   Table otherTb(name VARCHAR(200))\n" +
                        "   Join myJoin(personTb.firm = otherTb.name)\n" +
                        ")");
        try
        {
            compileTestSource("mapping.pure",
                    "###Mapping\n" +
                            "Mapping myMap\n" +
                            "(\n" +
                            "    Person: Relational\n" +
                            "            {\n" +
                            "                bla : [db]personTb.name," +
                            "                name : [db]@myJoin\n" +
                            "            }\n" +
                            ")\n");
            Assert.fail("Expected compile error");
        }
        catch (Exception e)
        {
            assertPureException(PureCompilationException.class, "Mapping error: The property 'name' returns a data type. However it's mapped to a Join.", "mapping.pure", 4, 5, e);
        }
    }

    @Test
    public void testMappingNonDataTypeShouldNotMapToColumn() throws Exception
    {
        compileTestSource("model.pure",
                "Class Person\n" +
                        "{\n" +
                        "   name:String[1];\n" +
                        "   other:Other[1];\n" +
                        "}\n" +
                        "Class Other\n" +
                        "{\n" +
                        "   name:String[1];\n" +
                        "}");

        compileTestSource("store.pure",
                "###Relational\n" +
                        "Database db\n" +
                        "(\n" +
                        "   Table personTb(name VARCHAR(200),firm VARCHAR(200))\n" +
                        "   Table otherTb(name VARCHAR(200))\n" +
                        "   Join myJoin(personTb.firm = otherTb.name)\n" +
                        ")\n");
        try
        {
            compileTestSource("mapping.pure",
                    "###Mapping\n" +
                            "Mapping myMap\n" +
                            "(\n" +
                            "    Person: Relational\n" +
                            "            {\n" +
                            "                other:[db]@myJoin|otherTb.name,\n" +
                            "                name:[db]personTb.name\n" +
                            "            }\n" +
                            ")\n");
            Assert.fail("Expected compile error");
        }
        catch (Exception e)
        {
            assertPureException(PureCompilationException.class, "Mapping error: The property 'other' doesn't return a data type. However it's mapped to a column or a function.", "mapping.pure", 4, 5, e);
        }
    }

    @Test
    public void testMappingJoinError() throws Exception
    {
        compileTestSource("model.pure",
                "Class Person\n" +
                        "{\n" +
                        "   name:String[1];\n" +
                        "   firm:Firm[1];\n" +
                        "   other:Other[1];\n" +
                        "}\n" +
                        "Class Firm\n" +
                        "{\n" +
                        "   name:String[1];\n" +
                        "}\n" +
                        "Class Other\n" +
                        "{\n" +
                        "   name:String[1];\n" +
                        "}");
        compileTestSource("store.pure",
                "###Relational\n" +
                        "Database db\n" +
                        "(\n" +
                        "   Table personTb(name VARCHAR(200),firm VARCHAR(200))\n" +
                        "   Table firmTb(name VARCHAR(200))\n" +
                        "   Table otherTb(name VARCHAR(200))\n" +
                        "   Join myJoin(personTb.firm = otherTb.name)\n" +
                        ")\n");

//        compileTestSource("mapping.pure",
//                "###Mapping\n" +
//                        "Mapping myMap(" +
//                        "    Firm[targetId]: Relational" +
//                        "          {" +
//                        "             name : [db]firmTb.name" +
//                        "          }" +
//                        "    Other: Relational" +
//                        "          {" +
//                        "             name : [db]otherTb.name" +
//                        "          }" +
//                        "    Person: Relational" +
//                        "            {" +
//                        "                firm[targetId]:[db]@myJoin," +
//                        "                other:[db]@myJoin," +
//                        "                name:[db]personTb.name" +
//                        "            }" +
//                        ")\n" +
//                "###Pure\n" +
//                "function test():Boolean[1]" +
//                "{" +
//                "   assertEquals('targetId', myMap.classMappingById('targetId')->cast(@meta::relational::mapping::RelationalInstanceSetImplementation).id);" +
//                "}");
        try
        {
            compileTestSource("mapping.pure",
                    "###Mapping\n" +
                            "Mapping myMap\n" +
                            "(\n" +
                            "    Firm[targetId]: Relational\n" +
                            "          {\n" +
                            "             name : [db]firmTb.name\n" +
                            "          }\n" +
                            "    Other: Relational\n" +
                            "          {\n" +
                            "             name : [db]otherTb.name\n" +
                            "          }\n" +
                            "    Person: Relational\n" +
                            "            {\n" +
                            "                firm[targetId]:[db]@myJoin,\n" +
                            "                other:[db]@myJoin,\n" +
                            "                name:[db]personTb.name\n" +
                            "            }\n" +
                            ")\n");
            Assert.fail("Expected compile error");
        }
        catch (Exception e)
        {
            assertPureException(PureCompilationException.class, "Mapping error: the join [db]@myJoin does not connect from the source table [db]personTb to the target table [db]firmTb; instead it connects to [db]otherTb", "mapping.pure", 14, 37, e);
        }
    }

    @Test
    public void testMappingMultipleJoins() throws Exception
    {
        compileTestSource("mapping.pure",
                "Class Person{name:String[1];firm:Firm[1];other:Other[1];}" +
                        "Class Firm{name:String[1];}" +
                        "Class Other{name:String[1];}\n" +
                        "###Relational\n" +
                        "Database db(Table personTb(name VARCHAR(200),firm VARCHAR(200))" +
                        "            Table firmTb(name VARCHAR(200))" +
                        "            Table otherTb(name VARCHAR(200))" +
                        "            Join myJoin(personTb.firm = otherTb.name)\n" +
                        "            Join otherJoin(otherTb.name = firmTb.name))\n" +
                        "###Mapping\n" +
                        "Mapping myMap(" +
                        "    Firm: Relational\n" +
                        "          {" +
                        "             name : [db]firmTb.name\n" +
                        "          }\n" +
                        "    Person: Relational" +
                        "            {" +
                        "                firm:[db]@myJoin > @otherJoin,\n" +
                        "                name:[db]personTb.name\n" +
                        "            }\n" +
                        ")\n");
        // TODO add asserts
        CoreInstance mapping = this.graphWalker.getMapping("myMap");
        Assert.assertNotNull(mapping);
        Assert.assertNotNull(mapping.getSourceInformation());
        Assert.assertEquals(6, mapping.getSourceInformation().getStartLine());
        Assert.assertEquals(12, mapping.getSourceInformation().getEndLine());
        CoreInstance classMapping = this.graphWalker.getClassMapping(mapping, "Firm");
        Assert.assertNotNull(classMapping);
        Assert.assertNotNull(classMapping.getSourceInformation());
        Assert.assertEquals(6, classMapping.getSourceInformation().getStartLine());
        Assert.assertEquals(8, classMapping.getSourceInformation().getEndLine());
    }

    @Test
    public void testMappingMultipleJoinsError() throws Exception
    {
        compileTestSource("model.pure",
                "Class Person\n" +
                        "{\n" +
                        "   name:String[1];\n" +
                        "   firm:Firm[1];\n" +
                        "   other:Other[1];\n" +
                        "}\n" +
                        "Class Firm\n" +
                        "{\n" +
                        "   name:String[1];\n" +
                        "}\n" +
                        "Class Other\n" +
                        "{\n" +
                        "   name:String[1];\n" +
                        "}\n");
        compileTestSource("store.pure",
                "###Relational\n" +
                        "Database db\n" +
                        "(\n" +
                        "   Table personTb(name VARCHAR(200), firm VARCHAR(200))\n" +
                        "   Table firmTb(name VARCHAR(200))\n" +
                        "   Table otherTb(name VARCHAR(200))\n" +
                        "   Table otherTb2(name VARCHAR(200))\n" +
                        "   Join myJoin(personTb.firm = otherTb.name)\n" +
                        "   Join otherJoin(otherTb2.name = firmTb.name)\n" +
                        ")\n");
        try
        {
            compileTestSource("mapping.pure",
                    "###Mapping\n" +
                            "Mapping myMap\n" +
                            "(\n" +
                            "    Firm: Relational\n" +
                            "          {\n" +
                            "             name : [db]firmTb.name\n" +
                            "          }\n" +
                            "    Person: Relational\n" +
                            "            {\n" +
                            "                firm:[db]@myJoin > @otherJoin,\n" +
                            "                name:[db]personTb.name\n" +
                            "            }\n" +
                            ")\n");
            Assert.fail("Expected compile error");
        }
        catch (Exception e)
        {
            assertPureException(PureCompilationException.class, "Mapping error: the join [db]@otherJoin does not contain the source table [db]otherTb", "mapping.pure", 10, 37, e);
        }
    }

    @Test
    public void testErrorInCrossMapping()
    {
        compileTestSource("model.pure",
                "Class Person\n" +
                        "{\n" +
                        "   name:String[1];\n" +
                        "}\n" +
                        "Class Firm\n" +
                        "{\n" +
                        "   name:String[1];\n" +
                        "}\n" +
                        "Association aa\n" +
                        "{\n" +
                        "   firm:Firm[1];\n" +
                        "   employees:Person[*];\n" +
                        "}");
        compileTestSource("store.pure",
                "###Relational\n" +
                        "Database db\n" +
                        "(\n" +
                        "   Table personTb(name VARCHAR(200),firmId INT)\n" +
                        "   Table firmTb(id INT, name VARCHAR(200))\n" +
                        "   Table otherTb(id INT, name VARCHAR(200))\n" +
                        "   Join myJoin(personTb.firmId = otherTb.id)\n" +
                        ")");
        try
        {
            compileTestSource("mapping.pure",
                    "###Mapping\n" +
                            "Mapping myMap1\n" +
                            "(\n" +
                            "    Firm: Relational\n" +
                            "          {\n" +
                            "             name : [db]firmTb.name,\n" +
                            "             employees : [db]@myJoin\n" +
                            "          }\n" +
                            ")\n" +
                            "Mapping myMap2\n" +
                            "(\n" +
                            "    Person: Relational\n" +
                            "            {\n" +
                            "                firm:[db]@myJoin,\n" +
                            "                name:[db]personTb.name\n" +
                            "            }\n" +
                            ")\n" +
                            "###Mapping\n" +
                            "Mapping myMap3(" +
                            "  include myMap1" +
                            "  include myMap2" +
                            ")");
            Assert.fail("Expected compile exception");
        }
        catch (Exception e)
        {
            assertPureException(PureCompilationException.class, "Mapping error: the join [db]@myJoin does not contain the source table [db]firmTb", "mapping.pure", 7, 31, e);
        }
    }

    @Test
    public void testGoodCrossMapping()
    {
        compileTestSource("model.pure",
                "Class Person\n" +
                        "{\n" +
                        "   name:String[1];\n" +
                        "}\n" +
                        "Class Firm\n" +
                        "{\n" +
                        "   name:String[1];\n" +
                        "}\n" +
                        "Association aa\n" +
                        "{\n" +
                        "   firm:Firm[1];" +
                        "   employees:Person[*];\n" +
                        "}");
        compileTestSource("store.pure",
                "###Relational\n" +
                        "Database db\n" +
                        "(\n" +
                        "   Table personTb(name VARCHAR(200),firmId INT)\n" +
                        "   Table firmTb(id INT, name VARCHAR(200))\n" +
                        "   Join myJoin(personTb.firmId = firmTb.id)\n" +
                        ")");
        compileTestSource("mapping.pure",
                "###Mapping\n" +
                        "Mapping myMap1\n" +
                        "(\n" +
                        "    Firm: Relational\n" +
                        "          {\n" +
                        "             name : [db]firmTb.name,\n" +
                        "             employees : [db]@myJoin\n" +
                        "          }\n" +
                        ")\n" +
                        "Mapping myMap2\n" +
                        "(\n" +
                        "    Person: Relational\n" +
                        "            {\n" +
                        "                firm:[db]@myJoin,\n" +
                        "                name:[db]personTb.name\n" +
                        "            }\n" +
                        ")\n" +
                        "Mapping myMap3\n" +
                        "(\n" +
                        "  include myMap1\n" +
                        "  include myMap2\n" +
                        ")\n");

        CoreInstance myMap1 = runtime.getCoreInstance("myMap1");
        Assert.assertNotNull(myMap1);

        CoreInstance myMap2 = runtime.getCoreInstance("myMap2");
        Assert.assertNotNull(myMap2);

        CoreInstance myMap3 = runtime.getCoreInstance("myMap3");
        Assert.assertNotNull(myMap3);

        ListIterable<? extends CoreInstance> myMap3Includes = Instance.getValueForMetaPropertyToManyResolved(myMap3, M3Properties.includes, processorSupport);
        Verify.assertSize(2, myMap3Includes);
        Assert.assertSame(myMap1, Instance.getValueForMetaPropertyToOneResolved(myMap3Includes.get(0), M3Properties.included, processorSupport));
        Assert.assertSame(myMap2, Instance.getValueForMetaPropertyToOneResolved(myMap3Includes.get(1), M3Properties.included, processorSupport));
    }

    @Test
    public void testIncludeSelf()
    {
        try
        {
            compileTestSource("mapping.pure",
                    "###Mapping\n" +
                            "import test::*;\n" +
                            "\n" +
                            "Mapping test::A\n" +
                            "(\n" +
                            "  include A\n" +
                            ")");
            Assert.fail("Expected compilation exception");
        }
        catch (Exception e)
        {
            assertPureException(PureCompilationException.class, "Circular include in mapping test::A: test::A -> test::A", "mapping.pure", 4, 15, e);
        }
    }

    @Test
    public void testIncludeLoop()
    {
        try
        {
            compileTestSource("mapping.pure",
                    "###Mapping\n" +
                            "import test::*;\n" +
                            "\n" +
                            "Mapping test::A\n" +
                            "(\n" +
                            "  include C\n" +
                            ")\n" +
                            "Mapping test::B\n" +
                            "(\n" +
                            "  include A\n" +
                            ")\n" +
                            "Mapping test::C\n" +
                            "(\n" +
                            "  include B\n" +
                            ")");
            Assert.fail("Expected compilation exception");
        }
        catch (Exception e)
        {
            assertPureException(PureCompilationException.class, Pattern.compile("Circular include in mapping ((test::A: test::A -> test::C -> test::B -> test::A)|(test::B: test::B -> test::A -> test::C -> test::B)|(test::C: test::C -> test::B -> test::A -> test::C))"), "mapping.pure", e);
        }
    }

    @Test
    public void testDoubleInclude()
    {
        try
        {
            compileTestSource("mapping.pure",
                    "###Mapping\n" +
                            "import test::*;\n" +
                            "\n" +
                            "Mapping test::A\n" +
                            "(\n" +
                            ")\n" +
                            "Mapping test::B\n" +
                            "(\n" +
                            "  include A\n" +
                            "  include A\n" +
                            ")");
            Assert.fail("Expected compilation exception");
        }
        catch (Exception e)
        {
            assertPureException(PureCompilationException.class, "Mapping test::A is included multiple times in test::B", "mapping.pure", 7, 15, e);
        }
    }

    @Test
    public void testIncludeWithStoreSubstitution()
    {
        compileTestSource("model.pure",
                "###Pure\n" +
                        "\n" +
                        "Class class1\n" +
                        "{\n" +
                        "   id : Integer[1];\n" +
                        "}\n" +
                        "\n" +
                        "Class class2\n" +
                        "{\n" +
                        "   id : Integer[1];\n" +
                        "}\n"
        );

        compileTestSource("store.pure",
                "###Relational\n" +
                        "Database test::db1\n" +
                        "(\n" +
                        "  Table T1 (id INT)\n" +
                        ")\n" +
                        "\n" +
                        "###Relational\n" +
                        "Database test::db2\n" +
                        "(\n" +
                        "  Table T2 (id INT)\n" +
                        ")\n" +
                        "\n" +
                        "###Relational\n" +
                        "Database test::db3\n" +
                        "(\n" +
                        "  include test::db1\n" +
                        "  include test::db2\n" +
                        ")\n");

        CoreInstance db1 = runtime.getCoreInstance("test::db1");
        Assert.assertNotNull(db1);

        CoreInstance db2 = runtime.getCoreInstance("test::db2");
        Assert.assertNotNull(db2);

        CoreInstance db3 = runtime.getCoreInstance("test::db3");
        Assert.assertNotNull(db3);

        compileTestSource("mapping.pure",
                "###Mapping\n" +
                        "import test::*;\n" +
                        "\n" +
                        "Mapping test::mapping12\n" +
                        "(\n" +
                        "   class1 : Relational\n" +
                        "   {\n" +
                        "      scope([db1]T1)\n" +
                        "      (\n" +
                        "         id : id\n" +
                        "      )\n" +
                        "   }\n" +
                        "   \n" +
                        "   class2 : Relational\n" +
                        "   {\n" +
                        "      scope([db2]T2)\n" +
                        "      (\n" +
                        "         id : id\n" +
                        "      )\n" +
                        "   }\n" +
                        ")\n" +
                        "\n" +
                        "Mapping test::mapping3\n" +
                        "(\n" +
                        "   include mapping12[db1 -> db3, db2 -> db3]\n" +
                        ")\n");

        CoreInstance mapping12 = runtime.getCoreInstance("test::mapping12");
        Assert.assertNotNull(mapping12);
        Verify.assertEmpty(Instance.getValueForMetaPropertyToManyResolved(mapping12, M3Properties.includes, processorSupport));

        CoreInstance mapping3 = runtime.getCoreInstance("test::mapping3");
        Assert.assertNotNull(mapping3);

        ListIterable<? extends CoreInstance> includes = Instance.getValueForMetaPropertyToManyResolved(mapping3, M3Properties.includes, processorSupport);
        Verify.assertSize(1, includes);
        CoreInstance include = includes.get(0);
        Assert.assertSame(mapping12, Instance.getValueForMetaPropertyToOneResolved(include, M3Properties.included, processorSupport));

        ListIterable<? extends CoreInstance> storeSubstitutions = Instance.getValueForMetaPropertyToManyResolved(include, M2MappingProperties.storeSubstitutions, processorSupport);
        Verify.assertSize(2, storeSubstitutions);
        CoreInstance storeSub1 = storeSubstitutions.get(0);
        Assert.assertSame(db1, Instance.getValueForMetaPropertyToOneResolved(storeSub1, M2MappingProperties.original, processorSupport));
        Assert.assertSame(db3, Instance.getValueForMetaPropertyToOneResolved(storeSub1, M2MappingProperties.substitute, processorSupport));

        CoreInstance storeSub2 = storeSubstitutions.get(1);
        Assert.assertSame(db2, Instance.getValueForMetaPropertyToOneResolved(storeSub2, M2MappingProperties.original, processorSupport));
        Assert.assertSame(db3, Instance.getValueForMetaPropertyToOneResolved(storeSub2, M2MappingProperties.substitute, processorSupport));
    }

    @Test
    public void testIncludeWithStoreSubstitutionToNonStore()
    {
        compileTestSource("stores.pure",
                "###Relational\n" +
                        "Database test::db1\n" +
                        "(\n" +
                        "  Table T1 (id INT)\n" +
                        ")\n" +
                        "\n" +
                        "###Pure\n" +
                        "Class test::db2\n" +
                        "{\n" +
                        "}");
        compileTestSource("mapping1.pure",
                "###Mapping\n" +
                        "Mapping test::mapping1\n" +
                        "(\n" +
                        ")\n");
        try
        {
            compileTestSource("mapping2.pure",
                    "###Mapping\n" +
                            "import test::*;\n" +
                            "Mapping test::mapping2\n" +
                            "(\n" +
                            "   include mapping1[db1 -> db2]\n" +
                            ")");
            Assert.fail("Expected compilation exception");
        }
        catch (Exception e)
        {
            assertPureException(PureCompilationException.class, "Store substitution error: test::db2 is not a Store", "mapping2.pure", 5, 12, e);
        }
    }

    @Test
    public void testIncludeWithStoreSubstitutionFromNonStore()
    {
        compileTestSource("stores.pure",
                "###Relational\n" +
                        "Database test::db1\n" +
                        "(\n" +
                        "  Table T1 (id INT)\n" +
                        ")\n" +
                        "\n" +
                        "###Pure\n" +
                        "Class test::db2\n" +
                        "{\n" +
                        "}");
        compileTestSource("mapping1.pure",
                "###Mapping\n" +
                        "Mapping test::mapping1\n" +
                        "(\n" +
                        ")\n");
        try
        {
            compileTestSource("mapping2.pure",
                    "###Mapping\n" +
                            "import test::*;\n" +
                            "Mapping test::mapping2\n" +
                            "(\n" +
                            "   include mapping1[db2 -> db1]\n" +
                            ")");
            Assert.fail("Expected compilation exception");
        }
        catch (Exception e)
        {
            assertPureException(PureCompilationException.class, "Store substitution error: test::db2 is not a Store", "mapping2.pure", 5, 12, e);
        }
    }

    @Test
    public void testIncludeWithStoreSubstitutionWithoutStoreInclude()
    {
        compileTestSource("stores.pure",
                "###Relational\n" +
                        "Database test::db1\n" +
                        "(\n" +
                        "  Table T1 (id INT)\n" +
                        ")\n" +
                        "\n" +
                        "###Relational\n" +
                        "Database test::db2\n" +
                        "(\n" +
                        "  Table T2 (id INT)\n" +
                        ")");
        compileTestSource("mapping1.pure",
                "###Mapping\n" +
                        "Mapping test::mapping1\n" +
                        "(\n" +
                        ")\n");
        try
        {
            compileTestSource("mapping2.pure",
                    "###Mapping\n" +
                            "import test::*;\n" +
                            "Mapping test::mapping2\n" +
                            "(\n" +
                            "   include mapping1[db1 -> db2]\n" +
                            ")");
            Assert.fail("Expected compilation exception");
        }
        catch (Exception e)
        {
            assertPureException(PureCompilationException.class, "Store substitution error: test::db2 does not include test::db1", "mapping2.pure", 5, 12, e);
        }
    }

    @Test
    public void testIncludeWithMultipleSubstitutionsForOneStore()
    {
        compileTestSource("stores.pure",
                "###Relational\n" +
                        "Database test::db1\n" +
                        "(\n" +
                        "  Table T1 (id INT)\n" +
                        ")\n" +
                        "\n" +
                        "###Relational\n" +
                        "Database test::db2\n" +
                        "(\n" +
                        "  include test::db1\n" +
                        "  Table T2 (id INT)\n" +
                        ")\n" +
                        "\n" +
                        "###Relational\n" +
                        "Database test::db3\n" +
                        "(\n" +
                        "  include test::db1\n" +
                        "  Table T3 (id INT)\n" +
                        ")");
        compileTestSource("mapping1.pure",
                "###Mapping\n" +
                        "Mapping test::mapping1\n" +
                        "(\n" +
                        ")\n");
        try
        {
            compileTestSource("mapping2.pure",
                    "###Mapping\n" +
                            "import test::*;\n" +
                            "Mapping test::mapping2\n" +
                            "(\n" +
                            "   include mapping1[db1 -> db2, db1 -> db3]\n" +
                            ")");
            Assert.fail("Expected compilation exception");
        }
        catch (Exception e)
        {
            assertPureException(PureCompilationException.class, "Store substitution error: multiple substitutions for test::db1", "mapping2.pure", 5, 12, e);
        }
    }

    @Test
    public void testIncludeWithStoreSubstitutionsForSubstitutedStore()
    {
        compileTestSource("stores.pure",
                "###Relational\n" +
                        "Database test::db1\n" +
                        "(\n" +
                        "  Table T1 (id INT)\n" +
                        ")\n" +
                        "\n" +
                        "###Relational\n" +
                        "Database test::db2\n" +
                        "(\n" +
                        "  include test::db1\n" +
                        "  Table T2 (id INT)\n" +
                        ")\n" +
                        "\n" +
                        "###Relational\n" +
                        "Database test::db3\n" +
                        "(\n" +
                        "  include test::db2\n" +
                        "  Table T3 (id INT)\n" +
                        ")");
        compileTestSource("mapping1.pure",
                "###Mapping\n" +
                        "Mapping test::mapping1\n" +
                        "(\n" +
                        ")\n");
        try
        {
            compileTestSource("mapping2.pure",
                    "###Mapping\n" +
                            "import test::*;\n" +
                            "Mapping test::mapping2\n" +
                            "(\n" +
                            "   include mapping1[db1 -> db2, db2 -> db3]\n" +
                            ")");
            Assert.fail("Expected compilation exception");
        }
        catch (Exception e)
        {
            assertPureException(PureCompilationException.class, "Store substitution error: test::db2 appears both as an original and a substitute", "mapping2.pure", 5, 12, e);
        }
    }

    @Test
    public void testFiltersAreAvailableFromIncludedStore()
    {
        compileTestSource("stores.pure", "###Relational\n" +
                "Database test::db1\n" +
                "(\n" +
                "  Table T1 (id INT)\n" +
                "  Filter idFilter(T1.id = 0)" +
                ")\n" +
                "###Relational\n" +
                "Database test::db2\n" +
                "(\n" +
                "  include test::db1\n" +
                "  Table T2 (id INT)\n" +
                "  Filter idFilter(T1.id != 0)" +
                ")\n" +
                "###Relational\n" +
                "Database test::db3\n" +
                "(\n" +
                "  include test::db2\n" +
                ")");
        compileTestSource("domain.pure", "###Pure\n" +
                "Class T1{id:Integer[1];}");
        compileTestSource("mapping1.pure", "###Mapping\n" +
                "import test::*;\n" +
                "Mapping test::mapping\n" +
                "(\n" +
                " T1[db3]: Relational{" +
                " ~filter [db3]idFilter" +
                "~mainTable[db3]T1" +
                " id : [db3]T1.id" +
                "}" +
                ")\n");
        CoreInstance testMapping = runtime.getCoreInstance("test::mapping");
        CoreInstance classMapping = Instance.getValueForMetaPropertyToOneResolved(testMapping, M2MappingProperties.classMappings, processorSupport);
        CoreInstance mainTableAlias = Instance.getValueForMetaPropertyToOneResolved(classMapping, M2RelationalProperties.mainTableAlias, processorSupport);
        CoreInstance filterMapping = Instance.getValueForMetaPropertyToOneResolved(classMapping, M2RelationalProperties.filter, processorSupport);
        CoreInstance op = Instance.getValueForMetaPropertyToOneResolved(filterMapping, M2RelationalProperties.filter, M2RelationalProperties.operation, processorSupport);
        Assert.assertTrue(Instance.instanceOf(op, "meta::relational::metamodel::DynaFunction", processorSupport));


    }


    @Test
    public void testDefaultMainTableForIncludedStore()
    {
        compileTestSource("stores.pure", "###Relational\n" +
                "Database test::db1\n" +
                "(\n" +
                "  Table T1 (id INT)\n" +
                "  Filter idFilter(T1.id = 0)" +
                ")\n" +
                "###Relational\n" +
                "Database test::db2\n" +
                "(\n" +
                "  include test::db1\n" +
                "  Table T2 (id INT)\n" +
                "  Filter idFilter(T1.id != 0)" +
                ")\n" +
                "###Relational\n" +
                "Database test::db3\n" +
                "(\n" +
                "  include test::db2\n" +
                ")");
        compileTestSource("domain.pure", "###Pure\n" +
                "Class T1{id:Integer[1];}");
        compileTestSource("mapping1.pure", "###Mapping\n" +
                "import test::*;\n" +
                "Mapping test::mapping\n" +
                "(\n" +
                " T1[db3]: Relational{" +
                " id : [db3]T1.id" +
                "}" +
                ")\n");
        CoreInstance testMapping = runtime.getCoreInstance("test::mapping");
        CoreInstance classMapping = Instance.getValueForMetaPropertyToOneResolved(testMapping, M2MappingProperties.classMappings, processorSupport);
        CoreInstance mainTableAlias = Instance.getValueForMetaPropertyToOneResolved(classMapping, M2RelationalProperties.mainTableAlias, processorSupport);

        CoreInstance db3 = runtime.getCoreInstance("test::db3");
        CoreInstance database = Instance.getValueForMetaPropertyToOneResolved(mainTableAlias, M2RelationalProperties.database, processorSupport);

        Assert.assertEquals(db3, database);
    }
}
