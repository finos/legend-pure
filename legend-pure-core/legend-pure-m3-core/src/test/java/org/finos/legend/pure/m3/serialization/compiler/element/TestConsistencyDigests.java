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

package org.finos.legend.pure.m3.serialization.compiler.element;

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.list.ImmutableList;
import org.eclipse.collections.api.map.MapIterable;
import org.eclipse.collections.api.map.MutableMap;
import org.finos.legend.pure.m3.serialization.compiler.reference.AbstractReferenceTest;
import org.finos.legend.pure.m3.serialization.compiler.reference.ReferenceIdProvider;
import org.finos.legend.pure.m3.serialization.compiler.reference.ReferenceIdProviders;
import org.finos.legend.pure.m3.serialization.compiler.strings.StringIndexer;
import org.finos.legend.pure.m4.coreinstance.SourceInformation;
import org.finos.legend.pure.m4.serialization.Writer;
import org.finos.legend.pure.m4.serialization.binary.BinaryWriters;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;

public class TestConsistencyDigests extends AbstractReferenceTest
{
    private static final String SOURCE_ID = "/ref_test/digests.pure";

    private static final String SOURCE =
            "import test::digests::*;\n" +
            "\n" +
            "Class test::digests::A\n" +
            "{\n" +
            "  name: String[1];\n" +
            "  doubled() {$this.name + $this.name}: String[1];\n" +
            "}\n" +
            "\n" +
            "Class test::digests::B extends A\n" +
            "[\n" +
            "  notEmpty: $this.values->size() > 0\n" +
            "]\n" +
            "{\n" +
            "  values: Integer[*];\n" +
            "}\n" +
            "\n" +
            "function test::digests::f(b: B[1]): String[*]\n" +
            "{\n" +
            "  $b.values->filter(v | $v > 17)->map(v | $b.doubled() + $v->toString())\n" +
            "}\n";

    private static final ImmutableList<String> ELEMENTS = Lists.immutable.with("test::digests::A", "test::digests::B", "test::digests::f_B_1__String_MANY_");

    // The encoding of the example of TestContentDigest, without the source information of its two instances
    private static final String EXAMPLE_ENCODING =
            "010000000D746573743A3A4578616D706C650200000001030000000201000000074578616D706C65020000000B746573" +
            "743A3A5468696E670500000003060000000201000000086368696C6472656E020000000B746573743A3A5468696E6703" +
            "0000000101000000010001000000056C6162656C020000000B746573743A3A5468696E6703000000010D000000056361" +
            "66C3A90000020000000A746573743A3A506172740400000019746573743A3A4578616D706C652E6368696C6472656E5B" +
            "305D0500000001060000000301000000056F776E6572020000000A746573743A3A506172740300000001010000000000" +
            "010000000474797065020000000A746573743A3A50617274030000000102000000206D6574613A3A707572653A3A6D65" +
            "74616D6F64656C3A3A747970653A3A416E7900010000000676616C756573020000000A746573743A3A50617274030000" +
            "000B030104FF090000000333303009000000172D313138303539313632303731373431313330333432340A000000052D" +
            "302E32350B000000043130303005000007EA010B06000007EA020B1407000007EA060B140D050900000003313230080C" +
            "04081E000000";

    private static final String EXAMPLE_DIGEST = "6BB9FE90C9716E8AC4EBC123A173AAEC";

    @After
    public void deleteSource()
    {
        runtime.delete(SOURCE_ID);
        runtime.compile();
    }

    @Test
    public void testExample()
    {
        SerializableConcreteElement example = TestContentDigest.newExample();
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        try (Writer writer = BinaryWriters.newBinaryWriter(stream))
        {
            DigestEncoder.encodeWithoutSourceInformation(writer, example);
        }
        Assert.assertEquals(EXAMPLE_ENCODING, TestContentDigest.toHex(stream.toByteArray()));
        Assert.assertEquals(EXAMPLE_DIGEST, elementDigest(example));
    }

    @Test
    public void testSourceInformationDoesNotMatter()
    {
        String expected = elementDigest(newElement(null, "x"));
        Assert.assertEquals(expected, elementDigest(newElement(new SourceInformation("s", 1, 2, 3, 4, 5, 6), "x")));
        Assert.assertEquals(expected, elementDigest(newElement(new SourceInformation("t", 9, 8, 7, 6, 5, 4), "x")));
        Assert.assertNotEquals(expected, elementDigest(newElement(null, "y")));

        // what is not hashed is not checked
        Assert.assertEquals(expected, elementDigest(newElement(new SourceInformation("\uD83D", 1, 2, 3, 4, 5, 6), "x")));
    }

    @Test
    public void testEverythingElseMatters()
    {
        PropertyValues values = PropertyValues.newPropertyValues("p", "a::C", Value.newStringValue("x"));
        InstanceData base = newInstance("n", "a::C", "r", 1, values);
        SerializableConcreteElement[] elements = {
                newElement("a::b", 1, base),
                newElement("a::c", 1, base),
                newElement("a::b", 2, base),
                newElement("a::b", 1, base, base),
                newElement("a::b", 1, newInstance("m", "a::C", "r", 1, values)),
                newElement("a::b", 1, newInstance(null, "a::C", "r", 1, values)),
                newElement("a::b", 1, newInstance("n", "a::D", "r", 1, values)),
                newElement("a::b", 1, newInstance("n", "a::C", "q", 1, values)),
                newElement("a::b", 1, newInstance("n", "a::C", null, 1, values)),
                newElement("a::b", 1, newInstance("n", "a::C", "r", 2, values)),
                newElement("a::b", 1, newInstance("n", "a::C", "r", 1)),
                newElement("a::b", 1, newInstance("n", "a::C", "r", 1, values, values)),
                newElement("a::b", 1, newInstance("n", "a::C", "r", 1, PropertyValues.newPropertyValues("q", "a::C", Value.newStringValue("x")))),
                newElement("a::b", 1, newInstance("n", "a::C", "r", 1, PropertyValues.newPropertyValues("p", "a::D", Value.newStringValue("x")))),
                newElement("a::b", 1, newInstance("n", "a::C", "r", 1, PropertyValues.newPropertyValues("p", "a::C", Value.newStringValue("y")))),
                newElement("a::b", 1, newInstance("n", "a::C", "r", 1, PropertyValues.newPropertyValues("p", "a::C", Reference.newExternalReference("x"))))
        };
        for (int i = 0; i < elements.length; i++)
        {
            for (int j = 0; j < i; j++)
            {
                Assert.assertNotEquals(i + " and " + j, elementDigest(elements[i]), elementDigest(elements[j]));
            }
        }
    }

    @Test
    public void testFileVersionsDoNotMatter()
    {
        compileTestSource(SOURCE_ID, SOURCE);
        MapIterable<String, SerializableConcreteElement> forms = generateForms();
        ConcreteElementDeserializer deserializer = ConcreteElementDeserializer.builder().withLoadedExtensions().build();
        for (int stringIndexVersion = 0; stringIndexVersion <= 3; stringIndexVersion++)
        {
            ConcreteElementSerializer serializer = ConcreteElementSerializer.builder(processorSupport)
                    .withLoadedExtensions()
                    .withStringIndexer(StringIndexer.builder().withLoadedExtensions().withDefaultVersion(stringIndexVersion).build())
                    .build();
            for (int elementVersion = 1; elementVersion <= 2; elementVersion++)
            {
                for (String path : ELEMENTS)
                {
                    ByteArrayOutputStream stream = new ByteArrayOutputStream();
                    serializer.serialize(stream, forms.get(path), elementVersion);
                    SerializableConcreteElement read = deserializer.deserialize(new ByteArrayInputStream(stream.toByteArray()));
                    Assert.assertEquals(path + ", element version " + elementVersion + ", string index version " + stringIndexVersion, elementDigest(forms.get(path)), elementDigest(read));
                }
            }
        }
    }

    @Test
    public void testSourceChanges()
    {
        compileTestSource(SOURCE_ID, SOURCE);
        MapIterable<String, SerializableConcreteElement> before = generateForms();

        // lines are added before all the elements
        MapIterable<String, SerializableConcreteElement> moved = compileAgain("// a comment\n\n" + SOURCE);
        for (String path : ELEMENTS)
        {
            Assert.assertNotEquals(path, TestContentDigest.toHex(ContentDigest.compute(before.get(path))), TestContentDigest.toHex(ContentDigest.compute(moved.get(path))));
            Assert.assertEquals(path, elementDigest(before.get(path)), elementDigest(moved.get(path)));
        }
        Assert.assertEquals(moduleDigest(before), moduleDigest(moved));

        // one element is changed
        MapIterable<String, SerializableConcreteElement> changed = compileAgain(SOURCE.replace("> 17", "> 18"));
        Assert.assertEquals(elementDigest(before.get(ELEMENTS.get(0))), elementDigest(changed.get(ELEMENTS.get(0))));
        Assert.assertEquals(elementDigest(before.get(ELEMENTS.get(1))), elementDigest(changed.get(ELEMENTS.get(1))));
        Assert.assertNotEquals(elementDigest(before.get(ELEMENTS.get(2))), elementDigest(changed.get(ELEMENTS.get(2))));
        Assert.assertNotEquals(moduleDigest(before), moduleDigest(changed));
    }

    @Test
    public void testModuleDigest()
    {
        byte[] exampleDigest = ConsistencyDigests.computeElementDigest(TestContentDigest.newExample());
        assertModuleDigest("5128343B13C0CFC9D7A3FCD9EA84571D53A74A1B9ACF16F69DAB78EDF3D0BE56", Maps.mutable.empty());
        assertModuleDigest("07F265BE7DDB1C6AC07CC67C3239507E362593E0AB4FD8060C6592D3B37580BD", Maps.mutable.with("test::Example", exampleDigest));

        // the last two paths are in the order of their UTF-16 code units, which is not that of their code points
        byte[] digest = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15};
        MutableMap<String, byte[]> digests = Maps.mutable.<String, byte[]>empty()
                .withKeyValue("test::Example", exampleDigest)
                .withKeyValue("a::b", digest)
                .withKeyValue("a::\u00e9", newDigest(0x33))
                .withKeyValue("a::\ud83d\ude00", newDigest(0x22))
                .withKeyValue("a::\uffee", newDigest(0x11));
        assertModuleDigest("2DE3383B1EDFE318D3D87EDAE4FE62BCAEBF4B8EF2659CD36B1BEDFE46AEF8EF", digests);
    }

    @Test
    public void testInvalidElementDigests()
    {
        assertInvalidModule("Cannot compute a digest of a module: the digest of a::b has 32 bytes, not 16", "a::b", ContentDigest.compute(TestContentDigest.newExample()));
        assertInvalidModule("Cannot compute a digest of a module: unpaired surrogate in the path: 'a::\\uD83D'", "a::\uD83D", newDigest(0));
    }

    private MapIterable<String, SerializableConcreteElement> compileAgain(String source)
    {
        deleteSource();
        compileTestSource(SOURCE_ID, source);
        return generateForms();
    }

    private MapIterable<String, SerializableConcreteElement> generateForms()
    {
        // a provider keeps the ids that it computes, so each compiled graph needs a new one
        ReferenceIdProvider referenceIdProvider = ReferenceIdProviders.builder().withAvailableExtensions().withProcessorSupport(processorSupport).build().provider();
        return ELEMENTS.toMap(path -> path, path -> SerializableConcreteElementGenerator.generate(runtime.getCoreInstance(path), referenceIdProvider, processorSupport));
    }

    private static SerializableConcreteElement newElement(SourceInformation sourceInfo, String value)
    {
        PropertyValues values = PropertyValues.newPropertyValues("p", "a::C", Value.newStringValue(value));
        return newElement("a::b", 1, InstanceData.newInstanceData("n", "a::C", sourceInfo, "r", 1, Lists.immutable.with(values)));
    }

    private static SerializableConcreteElement newElement(String path, int referenceIdVersion, InstanceData... instances)
    {
        return SerializableConcreteElement.newSerializableConcreteElement(path, referenceIdVersion, Lists.immutable.with(instances));
    }

    private static InstanceData newInstance(String name, String classifierPath, String referenceId, int compileStates, PropertyValues... propertyValues)
    {
        return InstanceData.newInstanceData(name, classifierPath, new SourceInformation("s", 1, 2, 3, 4, 5, 6), referenceId, compileStates, Lists.immutable.with(propertyValues));
    }

    private static byte[] newDigest(int b)
    {
        byte[] digest = new byte[16];
        Arrays.fill(digest, (byte) b);
        return digest;
    }

    private static String elementDigest(SerializableConcreteElement element)
    {
        return TestContentDigest.toHex(ConsistencyDigests.computeElementDigest(element));
    }

    private static String moduleDigest(MapIterable<String, SerializableConcreteElement> elements)
    {
        return TestContentDigest.toHex(ConsistencyDigests.computeModuleDigest(elements.collectValues((path, element) -> ConsistencyDigests.computeElementDigest(element))));
    }

    private static void assertModuleDigest(String expected, MapIterable<String, byte[]> elementDigests)
    {
        Assert.assertEquals(expected, TestContentDigest.toHex(ConsistencyDigests.computeModuleDigest(elementDigests)));
    }

    private static void assertInvalidModule(String expectedMessage, String path, byte[] elementDigest)
    {
        IllegalArgumentException e = Assert.assertThrows(IllegalArgumentException.class, () -> ConsistencyDigests.computeModuleDigest(Maps.mutable.with(path, elementDigest)));
        Assert.assertEquals(expectedMessage, e.getMessage());
    }
}
