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

package org.finos.legend.pure.m3.serialization.compiler.element;

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.api.list.MutableList;
import org.finos.legend.pure.m3.navigation.M3Paths;
import org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementDifference.Kind;
import org.finos.legend.pure.m3.serialization.compiler.metadata.BackReference;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ElementBackReferenceMetadata;
import org.finos.legend.pure.m3.serialization.filesystem.usercodestorage.classpath.ClassLoaderCodeStorage;
import org.finos.legend.pure.m3.serialization.filesystem.usercodestorage.composite.CompositeCodeStorage;
import org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiled;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.finos.legend.pure.m4.coreinstance.SourceInformation;
import org.finos.legend.pure.m4.coreinstance.primitive.date.DateFunctions;
import org.finos.legend.pure.m4.coreinstance.primitive.strictTime.StrictTimeFunctions;
import org.junit.After;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.Random;

public class TestConcreteElementComparer extends AbstractPureTestWithCoreCompiled
{
    private static final String SOURCE_ID = "comparerTest.pure";

    @BeforeClass
    public static void setUpRuntime()
    {
        setUpRuntime(getFunctionExecution(), new CompositeCodeStorage(new ClassLoaderCodeStorage(getCodeRepositories())), getExtra());
    }

    @After
    public void cleanRuntime()
    {
        runtime.delete(SOURCE_ID);
        runtime.compile();
    }

    @Test
    public void testCompiledElements()
    {
        compileTestSource(SOURCE_ID,
                "function test::f(x:Integer[1]):Integer[*]\n" +
                "{\n" +
                "  let y = $x + 1;\n" +
                "  let z = [1, 2, 3]->map(i | $i + $y);\n" +
                "  $z;\n" +
                "}\n");
        SerializableConcreteElement first = toSerializableForm("test::f_Integer_1__Integer_MANY_");
        assertNoDifferences(first, toSerializableForm("test::f_Integer_1__Integer_MANY_"));

        // a function before it moves everything, and changes the name of the lambda function
        cleanRuntime();
        compileTestSource(SOURCE_ID,
                "function test::e():Integer[1] { 1 }\n" +
                "function test::f(x:Integer[1]):Integer[*]\n" +
                "{\n" +
                "  let y = $x + 1;\n" +
                "  let z = [1, 2, 3]->map(i | $i + $y);\n" +
                "  $z;\n" +
                "}\n");
        SerializableConcreteElement moved = toSerializableForm("test::f_Integer_1__Integer_MANY_");
        ListIterable<ConcreteElementDifference> movedDifferences = compare(first, moved);
        Assert.assertEquals(
                Lists.fixedSize.with(Kind.SOURCE_INFORMATION, Kind.NAME).toSet(),
                movedDifferences.collect(ConcreteElementDifference::getKind).toSet());

        // there is another statement, and a change in the lambda function
        cleanRuntime();
        compileTestSource(SOURCE_ID,
                "function test::e():Integer[1] { 1 }\n" +
                "function test::f(x:Integer[1]):Integer[*]\n" +
                "{\n" +
                "  print('abc', 1);\n" +
                "  let y = $x + 1;\n" +
                "  let z = [1, 2, 3]->map(i | $i + $x);\n" +
                "  $z;\n" +
                "}\n");
        ListIterable<ConcreteElementDifference> differences = compare(first, toSerializableForm("test::f_Integer_1__Integer_MANY_"))
                .select(d -> (d.getKind() == Kind.VALUE) && !d.getProperty().equals("offset"));
        String function = "test::f_Integer_1__Integer_MANY_";
        String lambda = ".parametersValues[1].parametersValues[1].values";
        Assert.assertEquals(
                Lists.fixedSize.with(
                        function + ".expressionSequence[0]: value only in second: instance 2 (meta::pure::metamodel::valuespecification::SimpleFunctionExpression)",
                        function + ".expressionSequence[1]" + lambda + ".openVariables (second: " + function + ".expressionSequence[2]" + lambda + ".openVariables): value: first String 'y', second String 'x'",
                        function + ".expressionSequence[1]" + lambda + ".expressionSequence.parametersValues.values['y'].name (second: " +
                                function + ".expressionSequence[2]" + lambda + ".expressionSequence.parametersValues.values['x'].name): value: first String 'y', second String 'x'"),
                differences.collect(ConcreteElementDifference::toString));
        ConcreteElementDifference added = differences.get(0);
        Assert.assertNull(added.getFirstPath());
        Assert.assertNull(added.getFirst());
        Assert.assertEquals("expressionSequence", added.getProperty());

        // paths in the second element lead to its instances in the graph
        Assert.assertEquals(4, added.getSecondPath().resolve(processorSupport).getSourceInformation().getLine());
        Assert.assertEquals("x", differences.get(2).getSecondPath().resolve(processorSupport).getName());
    }

    @Test
    public void testElements()
    {
        InstanceData instance = newInstance("n", "a::C");
        SerializableConcreteElement element = newElement("a::b", 1, instance);
        assertNoDifferences(element, newElement("a::b", 1, newInstance("n", "a::C")));
        assertDifferences(element, newElement("a::c", 1, instance), "a::b (second: a::c): element path: first a::b, second a::c");
        assertDifferences(element, newElement("a::b", 2, instance), "a::b: reference id version: first 1, second 2");
        assertDifferences(element, newElement("a::b", 1, newInstance("n", "a::D")), "a::b: classifier: first a::C, second a::D");
        assertDifferences(element, newElement("a::b", 1, newInstance("m", "a::C")), "a::b: name: first n, second m");
        assertDifferences(element, newElement("a::b", 1, newInstance(null, "a::C")), "a::b: name only in first: n");

        // a different classifier does not stop the comparison at the element
        assertDifferences(
                newElement("a::b", 1, newInstance("n", "a::C", newProperty("p", 1))),
                newElement("a::b", 1, newInstance("n", "a::D", newProperty("p", 2))),
                "a::b: classifier: first a::C, second a::D",
                "a::b.p: value: first Integer 1, second Integer 2");
    }

    @Test
    public void testInstances()
    {
        SourceInformation sourceInfo = new SourceInformation("s.pure", 1, 2, 3, 4, 5, 6);
        SerializableConcreteElement element = newElement(newInternalReference("p", 1), newInstance("i", "a::D", sourceInfo, "a::b.p", 1));

        // the main position, which messages leave out, matters as well
        assertDifferences(element, newElement(newInternalReference("p", 1), newInstance("i", "a::D", new SourceInformation("s.pure", 1, 2, 3, 3, 5, 6), "a::b.p", 1)),
                "a::b.p: source information: first ?[s.pure:1,2,3,4,5,6]?, second ?[s.pure:1,2,3,3,5,6]?");
        assertDifferences(element, newElement(newInternalReference("p", 1), newInstance("i", "a::D", null, "a::b.p", 1)),
                "a::b.p: source information only in first: ?[s.pure:1,2,3,4,5,6]?");
        assertDifferences(element, newElement(newInternalReference("p", 1), newInstance("i", "a::D", sourceInfo, "a::b.q", 1)),
                "a::b.p: reference id: first a::b.p, second a::b.q");
        assertDifferences(newElement(newInternalReference("p", 1), newInstance("i", "a::D", sourceInfo, null, 1)), element,
                "a::b.p: reference id only in second: a::b.p");
        assertDifferences(element, newElement(newInternalReference("p", 1), newInstance("i", "a::D", sourceInfo, "a::b.p", 259)),
                "a::b.p: compile states: first 1 [PROCESSED], second 259 [PROCESSED, VALIDATED]");
        assertDifferences(element, newElement(newInternalReference("p", 1), newInstance("j", "a::D", sourceInfo, "a::b.p", 1)),
                "a::b.p: name: first i, second j");
        assertDifferences(element, newElement(newInternalReference("p", 1), newInstance("i", "a::E", sourceInfo, "a::b.p", 1)),
                "a::b.p: value: first instance 1 (a::D 'i'), second instance 1 (a::E 'i')");
    }

    @Test
    public void testProperties()
    {
        PropertyValues p = newProperty("p", 1);
        PropertyValues q = newProperty("q", 2, 3);
        assertDifferences(newElement(p, q), newElement(q), "a::b: property p only in first: [Integer 1]");
        assertDifferences(newElement(p), newElement(p, q), "a::b: property q only in second: [Integer 2, Integer 3]");
        assertDifferences(newElement(p, q), newElement(q, p), "a::b: property order: first [p, q], second [q, p]");
        assertDifferences(newElement(p), newElement(PropertyValues.newPropertyValues("p", "a::D", Value.newIntegerValue(1))),
                "a::b: source type of property p: first a::C, second a::D");

        // a property with no values is not the same as no property
        assertDifferences(newElement(newProperty("p", new int[0])), newElement(new PropertyValues[0]), "a::b: property p only in first: []");
        assertDifferences(newElement(newProperty("p", 1, 2, 3, 4, 5, 6, 7)), newElement(new PropertyValues[0]),
                "a::b: property p only in first: [Integer 1, Integer 2, Integer 3, Integer 4, Integer 5, and 2 more]");
    }

    @Test
    public void testValues()
    {
        ValueOrReference[] values = {
                Value.newBooleanValue(true),
                Value.newByteValue((byte) 5),
                Value.newDateValue(DateFunctions.newPureDate(2026)),
                Value.newStrictDateValue(DateFunctions.newPureDate(2026, 1, 2)),
                Value.newDateTimeValue(DateFunctions.newPureDate(2026, 1, 2, 3, 4, 5)),
                Value.newLatestDateValue(),
                Value.newIntegerValue(5),
                Value.newFloatValue(new BigDecimal("5.0")),
                Value.newFloatValue(new BigDecimal("0.0000000005")),
                Value.newDecimalValue(new BigDecimal("5.00")),
                Value.newDecimalValue(new BigDecimal("0.0000000005")),
                Value.newDecimalValue(new BigDecimal("5000")),
                Value.newDecimalValue(new BigDecimal("5E3")),
                Value.newStrictTimeValue(StrictTimeFunctions.newPureStrictTime(1, 2, 3)),
                Value.newStringValue("it's\n5"),
                Reference.newExternalReference("5"),
                Reference.newInternalReference(0),
                Reference.newInternalReference(5)
        };
        String[] descriptions = {
                "Boolean true",
                "Byte 5",
                "Date 2026",
                "StrictDate 2026-01-02",
                "DateTime 2026-01-02T03:04:05+0000",
                "LatestDate",
                "Integer 5",
                "Float 5.0",
                "Float 0.0000000005",
                "Decimal 5.00",
                "Decimal 0.0000000005",
                "Decimal 5000",
                "Decimal 5E3",
                "StrictTime 01:02:03",
                "String 'it\\'s\\n5'",
                "reference to 5",
                "instance 0 (a::C 'b' at a::b)",
                "missing instance 5"
        };
        for (int i = 0; i < values.length; i++)
        {
            for (int j = 0; j < values.length; j++)
            {
                SerializableConcreteElement first = newElement(PropertyValues.newPropertyValues("p", "a::C", values[i]));
                SerializableConcreteElement second = newElement(PropertyValues.newPropertyValues("p", "a::C", values[j]));
                if (i == j)
                {
                    assertNoDifferences(first, second);
                }
                else
                {
                    assertDifferences(first, second, "a::b.p: value: first " + descriptions[i] + ", second " + descriptions[j]);
                }
            }
        }
    }

    @Test
    public void testValueLists()
    {
        assertDifferences(newElement(newProperty("p", 1, 2, 3)), newElement(newProperty("p", 1, 5, 3)),
                "a::b.p[1]: value: first Integer 2, second Integer 5");
        assertDifferences(newElement(newProperty("p", 1, 2, 3, 4)), newElement(newProperty("p", 2, 3, 4)),
                "a::b.p[0]: value only in first: Integer 1");
        assertDifferences(newElement(newProperty("p", 1, 2, 3)), newElement(newProperty("p", 1, 5, 2, 3, 6)),
                "a::b.p[1]: value only in second: Integer 5",
                "a::b.p[4]: value only in second: Integer 6");
        assertDifferences(newElement(newProperty("p", 1, 2, 3, 4, 5)), newElement(newProperty("p", 6, 3, 7, 8, 5)),
                "a::b.p[0]: value: first Integer 1, second Integer 6",
                "a::b.p[1]: value only in first: Integer 2",
                "a::b.p[3] (second: a::b.p[2]): value: first Integer 4, second Integer 7",
                "a::b.p[3]: value only in second: Integer 8");
        assertDifferences(newElement(newProperty("p", 1, 2)), newElement(newProperty("p", 2, 1)),
                "a::b.p[0]: value only in first: Integer 1",
                "a::b.p[1]: value only in second: Integer 1");

        // one value has no index, unless the other side has more
        assertDifferences(newElement(newProperty("p", 1)), newElement(newProperty("p", 1, 2)),
                "a::b.p[1]: value only in second: Integer 2");
        assertDifferences(newElement(newProperty("p", 1)), newElement(newProperty("p", new int[0])),
                "a::b.p: value only in first: Integer 1");
    }

    @Test
    public void testInstanceInsertedBeforeOthers()
    {
        // the instance changes the indexes of those after it, but there is no difference in them apart from a value
        SerializableConcreteElement first = newElement(
                newInternalReference("properties", 1, 2),
                newInstance("x", "a::P", newProperty("name", "x"), newProperty("type", "Integer")),
                newInstance("y", "a::P", newProperty("name", "y"), newProperty("type", "Integer")));
        SerializableConcreteElement second = newElement(
                newInternalReference("properties", 1, 2, 3),
                newInstance("w", "a::P", newProperty("name", "w"), newProperty("type", "Integer")),
                newInstance("x", "a::P", newProperty("name", "x"), newProperty("type", "Integer")),
                newInstance("y", "a::P", newProperty("name", "y"), newProperty("type", "String")));
        assertDifferences(first, second,
                "a::b.properties['w']: value only in second: instance 1 (a::P 'w')",
                "a::b.properties['y'].type: value: first String 'Integer', second String 'String'");
        assertDifferences(second, first,
                "a::b.properties['w']: value only in first: instance 1 (a::P 'w')",
                "a::b.properties['y'].type: value: first String 'String', second String 'Integer'");

        // a path has the name of a value only if no other value could have the same name
        assertDifferences(
                newElement(PropertyValues.newPropertyValues("p", "a::C", Reference.newInternalReference(1), Reference.newExternalReference("z")), newInstance(null, "a::P", newProperty("name", "x", "y"))),
                newElement(PropertyValues.newPropertyValues("p", "a::C", Reference.newInternalReference(1), Reference.newExternalReference("z")), newInstance(null, "a::P", newProperty("name", "x"))),
                "a::b.p[0].name[1]: value only in first: String 'y'");
    }

    @Test
    public void testMatchRules()
    {
        // values match by what they have themselves first, although the first two of each side have the same classifier
        assertDifferences(
                newElement(newInternalReference("p", 1, 2), newInstance(null, "a::E", newProperty("f", "let")), newInstance(null, "a::E", newProperty("f", "print"), newProperty("g", 1))),
                newElement(newInternalReference("p", 1, 2, 3), newInstance(null, "a::E", newProperty("f", "assert")), newInstance(null, "a::E", newProperty("f", "let")), newInstance(null, "a::E", newProperty("f", "print"), newProperty("g", 1))),
                "a::b.p[0]: value only in second: instance 1 (a::E)");

        // then by name
        assertDifferences(
                newElement(newInternalReference("p", 1), newInstance("y", "a::E", newProperty("f", 1))),
                newElement(newInternalReference("p", 1, 2), newInstance("x", "a::E", newProperty("f", 2)), newInstance("y", "a::E", newProperty("f", 2))),
                "a::b.p[0]: value only in second: instance 1 (a::E 'x')",
                "a::b.p[0].f (second: a::b.p[1].f): value: first Integer 1, second Integer 2");

        // then by classifier, so that different names do not hide what is beneath them
        assertDifferences(
                newElement(newInternalReference("p", 1), newInstance("x$1", "a::E", newProperty("f", 1))),
                newElement(newInternalReference("p", 1, 2), newInstance("z", "a::D"), newInstance("x$2", "a::E", newProperty("f", 2))),
                "a::b.p[0]: value only in second: instance 1 (a::D 'z')",
                "a::b.p[0] (second: a::b.p[1]): name: first x$1, second x$2",
                "a::b.p[0].f (second: a::b.p[1].f): value: first Integer 1, second Integer 2");
    }

    @Test
    public void testSharedInstances()
    {
        InstanceData instance = newInstance(null, "a::D");
        SerializableConcreteElement shared = newElement(Lists.immutable.with(newInternalReference("p", 1), newInternalReference("q", 1)), instance);
        SerializableConcreteElement separate = newElement(Lists.immutable.with(newInternalReference("p", 1), newInternalReference("q", 2)), instance, instance);
        assertDifferences(shared, separate, "a::b.q: value: first instance 1 (a::D at a::b.p), second instance 2 (a::D)");
        assertDifferences(separate, shared, "a::b.q: value: first instance 2 (a::D), second instance 1 (a::D at a::b.p)");

        // in one property
        assertDifferences(newElement(newInternalReference("p", 1, 1), instance), newElement(newInternalReference("p", 1, 2), instance, instance),
                "a::b.p[1]: value: first instance 1 (a::D at a::b.p[0]), second instance 2 (a::D)");

        // instances that lead back to each other
        InstanceData owner = newInstance(null, "a::D", newInternalReference("owner", 0));
        InstanceData self = newInstance(null, "a::D", newInternalReference("owner", 1));
        assertNoDifferences(newElement(newInternalReference("p", 1), owner), newElement(newInternalReference("p", 1), owner));
        assertDifferences(newElement(newInternalReference("p", 1), owner), newElement(newInternalReference("p", 1), self),
                "a::b.p.owner: value: first instance 0 (a::C 'b' at a::b), second instance 1 (a::D at a::b.p)");
    }

    @Test
    public void testBackReferenceProperties()
    {
        // The specializations are compared after the values that they lead back to. On their own they all look the same, so
        // they would match in order.
        InstanceData specialization = newInstance(null, "a::G");
        assertDifferences(
                newElement(Lists.immutable.with(newInternalReference("specializations", 1, 2), newInternalReference("x", 1), newInternalReference("y", 2)), specialization, specialization),
                newElement(Lists.immutable.with(newInternalReference("specializations", 1, 2, 3), newInternalReference("w", 1), newInternalReference("x", 2), newInternalReference("y", 3)), specialization, specialization, specialization),
                "a::b: property w only in second: [instance 1 (a::G)]",
                "a::b.specializations[0]: value only in second: instance 1 (a::G)");
    }

    @Test
    public void testInstanceLists()
    {
        ListIterable<PropertyValues> properties = Lists.immutable.with(newInternalReference("p", 1), newInternalReference("q", 2));
        InstanceData d = newInstance(null, "a::D");
        InstanceData e = newInstance(null, "a::E");
        SerializableConcreteElement element = newElement(properties, d, e);

        // the same instances in another order
        assertDifferences(element, newElement(Lists.immutable.with(newInternalReference("p", 2), newInternalReference("q", 1)), e, d),
                "a::b: instance list: first instance 1 (a::D at a::b.p), second instance 1 (a::E at a::b.q)");

        // instances that the element does not lead to
        assertDifferences(element, newElement(properties, d, e, d), "a::b: instance list only in second: instance 3 (a::D)");
        assertDifferences(newElement(properties, d, e, e), newElement(properties, d, e, d),
                "a::b: instance list: first instance 3 (a::E), second instance 3 (a::D)");
        assertNoDifferences(newElement(properties, d, e, e), newElement(properties, d, e, e));

        // not reported with another difference
        assertDifferences(element, newElement(Lists.immutable.with(newInternalReference("p", 2), newInternalReference("q", 1), newProperty("r", 1)), e, d),
                "a::b: property r only in second: [Integer 1]");
    }

    @Test
    public void testDifferencesIfAndOnlyIfNotEqual()
    {
        // small forms, of which the second is like the first, except that one of the choices that made it is different
        Random random = new Random(20261218);
        int equal = 0;
        int similar = 0;
        for (int i = 0; i < 20_000; i++)
        {
            long seed = random.nextLong();
            SerializableConcreteElement first = new RandomFormBuilder(seed, -1).build();
            SerializableConcreteElement second = new RandomFormBuilder(seed, random.nextInt(60)).build();
            MutableList<ConcreteElementDifference> differences = compare(first, second);
            MutableList<ConcreteElementDifference> reverse = compare(second, first);
            if (first.equals(second))
            {
                equal++;
            }
            else if (differences.size() <= 2)
            {
                similar++;
            }
            Assert.assertEquals(first + "\n" + second + "\n" + differences.makeString("\n"), first.equals(second), differences.isEmpty());
            Assert.assertEquals(first + "\n" + second + "\n" + reverse.makeString("\n"), first.equals(second), reverse.isEmpty());
        }
        Assert.assertTrue(equal + " equal, " + similar + " similar", (equal > 1000) && (similar > 1000));
    }

    @Test
    public void testBackReferences()
    {
        BackReference application = BackReference.newApplication("a::f.expressionSequence[0]");
        BackReference usage1 = BackReference.newReferenceUsage("a::f", "returnType", 0, new SourceInformation("s.pure", 1, 2, 3, 4, 5, 6));
        BackReference usage2 = BackReference.newReferenceUsage("a::f", "returnType", 0, new SourceInformation("s.pure", 2, 2, 4, 4, 6, 6));
        ElementBackReferenceMetadata first = ElementBackReferenceMetadata.builder("a::b").withReferenceIdVersion(1)
                .withInstanceBackReferenceMetadata("a::b", application, usage1)
                .withInstanceBackReferenceMetadata("a::b.properties['x']", application)
                .build();
        ElementBackReferenceMetadata second = ElementBackReferenceMetadata.builder("a::b").withReferenceIdVersion(1)
                .withInstanceBackReferenceMetadata("a::b", usage2, application)
                .withInstanceBackReferenceMetadata("a::b.properties['y']", application)
                .build();
        MutableList<ConcreteElementDifference> differences = Lists.mutable.empty();
        ConcreteElementComparer.compareBackReferences(first, first, differences::add);
        ConcreteElementComparer.compareBackReferences(first, ElementBackReferenceMetadata.builder(first).withReferenceIdVersion(1).build(), differences::add);
        Assert.assertEquals(Lists.fixedSize.empty(), differences);

        ConcreteElementComparer.compareBackReferences(first, second, differences::add);
        Assert.assertEquals(
                Lists.fixedSize.with(
                        "a::b: back reference only in first: " + usage1,
                        "a::b: back reference only in second: " + usage2,
                        "a::b.properties['x']: back reference only in first: " + application,
                        "a::b.properties['y']: back reference only in second: " + application),
                differences.collect(ConcreteElementDifference::toString));
        Assert.assertEquals("a::b.properties['x']", differences.get(2).getInstanceReferenceId());

        differences.clear();
        ElementBackReferenceMetadata other = ElementBackReferenceMetadata.builder("a::c").withReferenceIdVersion(2).build();
        ConcreteElementComparer.compareBackReferences(ElementBackReferenceMetadata.builder("a::b").withReferenceIdVersion(1).build(), other, differences::add);
        Assert.assertEquals(
                Lists.fixedSize.with(
                        "a::b (second: a::c): element path: first a::b, second a::c",
                        "a::b (second: a::c): reference id version: first 1, second 2"),
                differences.collect(ConcreteElementDifference::toString));
    }

    private static SerializableConcreteElement toSerializableForm(String path)
    {
        CoreInstance element = runtime.getCoreInstance(path);
        Assert.assertNotNull(path, element);
        ConcreteElementSerializer serializer = ConcreteElementSerializer.builder(processorSupport).withLoadedExtensions().build();
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        serializer.serialize(stream, element);
        return serializer.getDeserializer().deserialize(new ByteArrayInputStream(stream.toByteArray()));
    }

    private static MutableList<ConcreteElementDifference> compare(SerializableConcreteElement first, SerializableConcreteElement second)
    {
        MutableList<ConcreteElementDifference> differences = Lists.mutable.empty();
        ConcreteElementComparer.compare(first, second, differences::add);
        return differences;
    }

    private static void assertNoDifferences(SerializableConcreteElement first, SerializableConcreteElement second)
    {
        Assert.assertEquals(first, second);
        assertDifferences(first, second);
    }

    private static void assertDifferences(SerializableConcreteElement first, SerializableConcreteElement second, String... expected)
    {
        Assert.assertEquals(Lists.fixedSize.with(expected).makeString("\n"), compare(first, second).makeString("\n"));
    }

    private static SerializableConcreteElement newElement(String path, int referenceIdVersion, InstanceData... instances)
    {
        return SerializableConcreteElement.newSerializableConcreteElement(path, referenceIdVersion, Lists.immutable.with(instances));
    }

    private static SerializableConcreteElement newElement(PropertyValues... properties)
    {
        return newElement(Lists.immutable.with(properties));
    }

    private static SerializableConcreteElement newElement(PropertyValues property, InstanceData second, InstanceData... others)
    {
        return newElement(Lists.immutable.with(property), Lists.immutable.with(second).newWithAll(Lists.immutable.with(others)));
    }

    private static SerializableConcreteElement newElement(ListIterable<PropertyValues> properties, InstanceData... others)
    {
        return newElement(properties, Lists.immutable.with(others));
    }

    private static SerializableConcreteElement newElement(ListIterable<PropertyValues> properties, ListIterable<InstanceData> others)
    {
        InstanceData element = InstanceData.newInstanceData("b", "a::C", null, null, 0, properties);
        return SerializableConcreteElement.newSerializableConcreteElement("a::b", 1, Lists.immutable.with(element).newWithAll(others));
    }

    private static InstanceData newInstance(String name, String classifier, PropertyValues... properties)
    {
        return InstanceData.newInstanceData(name, classifier, null, null, 0, Lists.immutable.with(properties));
    }

    private static InstanceData newInstance(String name, String classifier, SourceInformation sourceInfo, String referenceId, int compileStates)
    {
        return InstanceData.newInstanceData(name, classifier, sourceInfo, referenceId, compileStates, Lists.immutable.empty());
    }

    private static PropertyValues newProperty(String name, int... values)
    {
        MutableList<ValueOrReference> list = Lists.mutable.empty();
        for (int value : values)
        {
            list.add(Value.newIntegerValue(value));
        }
        return PropertyValues.newPropertyValues(name, "a::C", list);
    }

    private static PropertyValues newProperty(String name, String... values)
    {
        return PropertyValues.newPropertyValues(name, "a::C", Lists.immutable.with(values).collect(Value::newStringValue));
    }

    private static PropertyValues newInternalReference(String name, int... ids)
    {
        MutableList<ValueOrReference> list = Lists.mutable.empty();
        for (int id : ids)
        {
            list.add(Reference.newInternalReference(id));
        }
        return PropertyValues.newPropertyValues(name, "a::C", list);
    }

    private static class RandomFormBuilder
    {
        private final Random random;
        private int choicesUntilChange;

        private RandomFormBuilder(long seed, int choicesUntilChange)
        {
            this.random = new Random(seed);
            this.choicesUntilChange = choicesUntilChange;
        }

        private int choose(int count)
        {
            int choice = this.random.nextInt(count);
            return (this.choicesUntilChange-- == 0) ? ((choice + 1) % count) : choice;
        }

        private SerializableConcreteElement build()
        {
            int instanceCount = 1 + choose(5);
            MutableList<InstanceData> instances = Lists.mutable.empty();
            for (int i = 0; i < instanceCount; i++)
            {
                instances.add(buildInstance(instanceCount));
            }
            return SerializableConcreteElement.newSerializableConcreteElement("a::b" + choose(2), 1 + choose(2), instances.toImmutable());
        }

        private InstanceData buildInstance(int instanceCount)
        {
            String name = new String[]{null, "x", "y"}[choose(3)];
            String classifier = "a::C" + choose(2);
            SourceInformation sourceInfo = (choose(2) == 0) ? null : new SourceInformation("s.pure", 1, 1, 1 + choose(2), 1, 3, 1);
            String referenceId = new String[]{null, "a::b.p", "a::b.q"}[choose(3)];
            int compileStates = choose(4);
            MutableList<PropertyValues> properties = Lists.mutable.empty();
            for (int i = 0, count = choose(4); i < count; i++)
            {
                properties.add(buildProperty(instanceCount));
            }
            return InstanceData.newInstanceData(name, classifier, sourceInfo, referenceId, compileStates, properties);
        }

        private PropertyValues buildProperty(int instanceCount)
        {
            // a property can be there twice, and an internal reference can be to an instance that is not there
            String name = new String[]{"name", "p", "specializations"}[choose(3)];
            String sourceType = "a::C" + choose(2);
            MutableList<ValueOrReference> values = Lists.mutable.empty();
            for (int i = 0, count = choose(4); i < count; i++)
            {
                int kind = choose(4);
                values.add((kind == 0) ? Value.newStringValue("x" + choose(2)) :
                           (kind == 1) ? Reference.newExternalReference("x" + choose(2)) :
                           Reference.newInternalReference(choose(instanceCount + 1)));
            }
            return PropertyValues.newPropertyValues(name, sourceType, values);
        }
    }
}
