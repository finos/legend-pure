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
import org.finos.legend.pure.m3.serialization.compiler.CanonicalDeflater;
import org.finos.legend.pure.m4.coreinstance.SourceInformation;
import org.finos.legend.pure.m4.coreinstance.primitive.date.DateFunctions;
import org.finos.legend.pure.m4.coreinstance.primitive.strictTime.StrictTimeFunctions;
import org.finos.legend.pure.m4.serialization.Writer;
import org.finos.legend.pure.m4.serialization.binary.BinaryWriters;
import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;

public class TestContentDigest
{
    private static final String SOURCE_ID = "/test/example.pure";
    private static final int HEADER_LENGTH = 16;

    // The example's file, with element version 1 and reference id version 1
    private static final String EXAMPLE_FILE =
            "014FD4C4B66395B90000000100000001000000030000000F0201300204506172740205636166C3A90204746573740205" +
            "5468696E6702056C6162656C02074578616D706C6502076578616D706C654202DAD8C0A2D74202DADB2202DEA64202DA" +
            "DD8202DAE22202E3E0E3E4000000000201DDE180010101070401000300000002A2E1000000010001DCE100000001E0D9" +
            "00DF8002030203032880E5010000000399DF000000010000A3DF0000000180C587DF0000000B4120FFA1012CA900160B" +
            "503B1014474A0B1E2218B34030000219B800040A00C1000007EA0BCA000007EA0B14D5000007EA0B140D050900030C00" +
            "D863081E";

    private static final String EXAMPLE_ENCODING =
            "010000000D746573743A3A4578616D706C650200000001030000000201000000074578616D706C65020000000B746573" +
            "743A3A5468696E6703000000122F746573742F6578616D706C652E707572650000000100000001000000010000000700" +
            "000004000000010500000003060000000201000000086368696C6472656E020000000B746573743A3A5468696E670300" +
            "00000101000000010001000000056C6162656C020000000B746573743A3A5468696E6703000000010D00000005636166" +
            "C3A90000020000000A746573743A3A5061727403000000122F746573742F6578616D706C652E70757265000000020000" +
            "0003000000020000000300000003000000280400000019746573743A3A4578616D706C652E6368696C6472656E5B305D" +
            "0500000001060000000301000000056F776E6572020000000A746573743A3A5061727403000000010100000000000100" +
            "00000474797065020000000A746573743A3A50617274030000000102000000206D6574613A3A707572653A3A6D657461" +
            "6D6F64656C3A3A747970653A3A416E7900010000000676616C756573020000000A746573743A3A50617274030000000B" +
            "030104FF090000000333303009000000172D313138303539313632303731373431313330333432340A000000052D302E" +
            "32350B000000043130303005000007EA010B06000007EA020B1407000007EA060B140D050900000003313230080C0408" +
            "1E000000";

    private static final String EXAMPLE_DIGEST = "BF044C1887DBF1C6315EEF971EC0549C8239BE5CF368E4B0B93536C01063640B";

    private static final char[] HEX_DIGITS = "0123456789ABCDEF".toCharArray();

    @Test
    public void testExample()
    {
        SerializableConcreteElement example = newExample();
        Assert.assertEquals(EXAMPLE_ENCODING, encode(example));
        assertDigest(EXAMPLE_DIGEST, example);
    }

    @Test
    public void testExampleFromFiles()
    {
        // the digest is the same whatever element version wrote the file
        ConcreteElementDeserializer deserializer = ConcreteElementDeserializer.builder().withLoadedExtensions().build();

        byte[] v1 = fromHex(EXAMPLE_FILE);
        SerializableConcreteElement fromV1 = deserializer.deserialize(new ByteArrayInputStream(v1));
        Assert.assertEquals(newExample(), fromV1);
        assertDigest(EXAMPLE_DIGEST, fromV1);

        byte[] payload = CanonicalDeflater.deflate(Arrays.copyOfRange(v1, HEADER_LENGTH, v1.length));
        byte[] v2 = Arrays.copyOf(v1, HEADER_LENGTH + payload.length);
        v2[11] = 2;
        System.arraycopy(payload, 0, v2, HEADER_LENGTH, payload.length);
        assertDigest(EXAMPLE_DIGEST, deserializer.deserialize(new ByteArrayInputStream(v2)));
    }

    @Test
    public void testAbsentFields()
    {
        // an instance with no name, source information, reference id, or properties
        InstanceData instance = InstanceData.newInstanceData(null, "a::C", null, null, 0, Lists.immutable.empty());
        String expected = "01 00000004 613A3A62  02 00000001  03 00000001  02 00000004 613A3A43  05 00000000  06 00000000  00  00";
        Assert.assertEquals(expected.replace(" ", ""), encode(newElement(instance)));

        // an empty name is not an absent one
        InstanceData emptyName = InstanceData.newInstanceData("", "a::C", null, null, 0, Lists.immutable.empty());
        Assert.assertNotEquals(digest(newElement(instance)), digest(newElement(emptyName)));
    }

    @Test
    public void testEveryPartMatters()
    {
        // each form differs from the first in one way, so no two digests are the same
        SourceInformation sourceInfo = new SourceInformation("s", 1, 2, 3, 4, 5, 6);
        PropertyValues values = PropertyValues.newPropertyValues("p", "a::C", Value.newStringValue("x"));
        InstanceData base = InstanceData.newInstanceData("n", "a::C", sourceInfo, "r", 1, Lists.immutable.with(values));
        SerializableConcreteElement[] elements = {
                newElement(base),
                SerializableConcreteElement.newSerializableConcreteElement("a::c", 1, Lists.immutable.with(base)),
                SerializableConcreteElement.newSerializableConcreteElement("a::b", 2, Lists.immutable.with(base)),
                newElement(base, base),
                newElement(InstanceData.newInstanceData("m", "a::C", sourceInfo, "r", 1, Lists.immutable.with(values))),
                newElement(InstanceData.newInstanceData(null, "a::C", sourceInfo, "r", 1, Lists.immutable.with(values))),
                newElement(InstanceData.newInstanceData("n", "a::D", sourceInfo, "r", 1, Lists.immutable.with(values))),
                newElement(InstanceData.newInstanceData("n", "a::C", null, "r", 1, Lists.immutable.with(values))),
                newElement(InstanceData.newInstanceData("n", "a::C", new SourceInformation("t", 1, 2, 3, 4, 5, 6), "r", 1, Lists.immutable.with(values))),
                newElement(InstanceData.newInstanceData("n", "a::C", new SourceInformation("s", 9, 2, 3, 4, 5, 6), "r", 1, Lists.immutable.with(values))),
                newElement(InstanceData.newInstanceData("n", "a::C", new SourceInformation("s", 1, 9, 3, 4, 5, 6), "r", 1, Lists.immutable.with(values))),
                newElement(InstanceData.newInstanceData("n", "a::C", new SourceInformation("s", 1, 2, 9, 4, 5, 6), "r", 1, Lists.immutable.with(values))),
                newElement(InstanceData.newInstanceData("n", "a::C", new SourceInformation("s", 1, 2, 3, 9, 5, 6), "r", 1, Lists.immutable.with(values))),
                newElement(InstanceData.newInstanceData("n", "a::C", new SourceInformation("s", 1, 2, 3, 4, 9, 6), "r", 1, Lists.immutable.with(values))),
                newElement(InstanceData.newInstanceData("n", "a::C", new SourceInformation("s", 1, 2, 3, 4, 5, 9), "r", 1, Lists.immutable.with(values))),
                newElement(InstanceData.newInstanceData("n", "a::C", sourceInfo, "q", 1, Lists.immutable.with(values))),
                newElement(InstanceData.newInstanceData("n", "a::C", sourceInfo, null, 1, Lists.immutable.with(values))),
                newElement(InstanceData.newInstanceData("n", "a::C", sourceInfo, "r", 2, Lists.immutable.with(values))),
                newElement(InstanceData.newInstanceData("n", "a::C", sourceInfo, "r", 1, Lists.immutable.empty())),
                newElement(InstanceData.newInstanceData("n", "a::C", sourceInfo, "r", 1, Lists.immutable.with(values, values))),
                newElement(InstanceData.newInstanceData("n", "a::C", sourceInfo, "r", 1, Lists.immutable.with(PropertyValues.newPropertyValues("q", "a::C", Value.newStringValue("x"))))),
                newElement(InstanceData.newInstanceData("n", "a::C", sourceInfo, "r", 1, Lists.immutable.with(PropertyValues.newPropertyValues("p", "a::D", Value.newStringValue("x"))))),
                newElement(InstanceData.newInstanceData("n", "a::C", sourceInfo, "r", 1, Lists.immutable.with(PropertyValues.newPropertyValues("p", "a::C", Value.newStringValue("y"))))),
                newElement(InstanceData.newInstanceData("n", "a::C", sourceInfo, "r", 1, Lists.immutable.with(PropertyValues.newPropertyValues("p", "a::C", Reference.newExternalReference("x"))))),
                newElement(InstanceData.newInstanceData("n", "a::C", sourceInfo, "r", 1, Lists.immutable.with(PropertyValues.newPropertyValues("p", "a::C", Value.newStringValue("x"), Value.newStringValue("x")))))
        };
        for (int i = 0; i < elements.length; i++)
        {
            for (int j = 0; j < i; j++)
            {
                Assert.assertNotEquals(i + " and " + j, digest(elements[i]), digest(elements[j]));
            }
        }
    }

    @Test
    public void testValues()
    {
        assertValue("01 00000007", Reference.newInternalReference(7));
        assertValue("02 00000009613A3A622E635B305D", Reference.newExternalReference("a::b.c[0]"));
        assertValue("03 00", Value.newBooleanValue(false));
        assertValue("03 01", Value.newBooleanValue(true));
        assertValue("04 00", Value.newByteValue((byte) 0));
        assertValue("04 7F", Value.newByteValue((byte) 127));
        assertValue("04 80", Value.newByteValue((byte) -128));
        assertValue("05 000007EA00", Value.newDateValue(DateFunctions.newPureDate(2026)));
        assertValue("05 FFFFFFD400", Value.newDateValue(DateFunctions.newPureDate(-44)));
        assertValue("05 000007EA010B", Value.newDateValue(DateFunctions.newPureDate(2026, 11)));
        assertValue("06 000007EA020B14", Value.newStrictDateValue(DateFunctions.newPureDate(2026, 11, 20)));
        assertValue("07 000007EA030B140D", Value.newDateTimeValue(DateFunctions.newPureDate(2026, 11, 20, 13)));
        assertValue("07 000007EA040B140D05", Value.newDateTimeValue(DateFunctions.newPureDate(2026, 11, 20, 13, 5)));
        assertValue("07 000007EA050B140D0509", Value.newDateTimeValue(DateFunctions.newPureDate(2026, 11, 20, 13, 5, 9)));
        assertValue("07 000007EA060B140D05090000000430303730", Value.newDateTimeValue(DateFunctions.newPureDate(2026, 11, 20, 13, 5, 9, "0070")));
        assertValue("08", Value.newLatestDateValue());
        assertValue("09 0000000130", Value.newIntegerValue(0));
        assertValue("09 000000032D3137", Value.newIntegerValue(-17));
        assertValue("09 0000000A32313437343833363438", Value.newIntegerValue(2147483648L));
        assertValue("09 000000143138343436373434303733373039353531363136", Value.newIntegerValue(new BigInteger("18446744073709551616")));
        assertValue("0A 00000003302E30", Value.newFloatValue("0.0"));
        assertValue("0A 000000042D372E35", Value.newFloatValue("-7.5"));
        assertValue("0A 0000000431302E30", Value.newFloatValue("10.0"));
        assertValue("0A 00000005302E303031", Value.newFloatValue("0.001"));
        assertValue("0A 0000000C302E30303030303030303031", Value.newFloatValue(new BigDecimal("1E-10")));
        assertValue("0B 0000000137", Value.newDecimalValue("7"));
        assertValue("0B 00000004372E3530", Value.newDecimalValue("7.50"));
        assertValue("0B 00000003314533", Value.newDecimalValue("1E3"));
        assertValue("0B 000000052D31354532", Value.newDecimalValue("-1.5e3"));
        assertValue("0B 00000003304535", Value.newDecimalValue("0E5"));
        assertValue("0B 0000000C314532313437343833363438", Value.newDecimalValue("1E2147483648"));
        assertValue("0C 04081E", Value.newStrictTimeValue(StrictTimeFunctions.newPureStrictTime(8, 30)));
        assertValue("0C 05081E0F", Value.newStrictTimeValue(StrictTimeFunctions.newPureStrictTime(8, 30, 15)));
        assertValue("0C 06081E0F00000003303031", Value.newStrictTimeValue(StrictTimeFunctions.newPureStrictTime(8, 30, 15, "001")));
        assertValue("0D 00000000", Value.newStringValue(""));
        assertValue("0D 0000000E6974277320C3A9E282ACF09F9880", Value.newStringValue("it's \u00e9\u20ac\ud83d\ude00"));
    }

    @Test
    public void testIntegerTypeDoesNotMatter()
    {
        String expected = digest(newElement(Value.newIntegerValue(5)));
        Assert.assertEquals(expected, digest(newElement(Value.newIntegerValue(5L))));
        Assert.assertEquals(expected, digest(newElement(Value.newIntegerValue(BigInteger.valueOf(5)))));
        Assert.assertNotEquals(expected, digest(newElement(Value.newIntegerValue(6))));
        Assert.assertNotEquals(expected, digest(newElement(Value.newDecimalValue("5"))));
    }

    @Test
    public void testDecimalScale()
    {
        // Decimals of different scales are different, even if they are the same number
        Assert.assertNotEquals(digest(newElement(Value.newDecimalValue("7.5"))), digest(newElement(Value.newDecimalValue("7.50"))));
        Assert.assertNotEquals(digest(newElement(Value.newDecimalValue("7"))), digest(newElement(Value.newDecimalValue("7.0"))));
        Assert.assertNotEquals(digest(newElement(Value.newDecimalValue("1000"))), digest(newElement(Value.newDecimalValue("1E3"))));
        Assert.assertNotEquals(digest(newElement(Value.newDecimalValue("10E2"))), digest(newElement(Value.newDecimalValue("1E3"))));
    }

    @Test
    public void testNonCanonicalFloats()
    {
        for (BigDecimal value : new BigDecimal[]{new BigDecimal("10"), new BigDecimal("1.0E+7"), new BigDecimal("7.50"), new BigDecimal("0.00"), new BigDecimal("-1.2300")})
        {
            assertInvalid("Cannot compute a digest of a::b: non-canonical Float in a value of property 'p' of instance 0: " + value, newElement(Value.newFloatValue(value)));
        }
    }

    @Test
    public void testUnpairedSurrogates()
    {
        String bad = "x\uD83D";
        String escaped = "'x\\uD83D'";
        InstanceData good = InstanceData.newInstanceData("n", "a::C", null, null, 0, Lists.immutable.empty());

        assertInvalid("Cannot compute a digest of x\\uD83D: unpaired surrogate in the path: " + escaped,
                SerializableConcreteElement.newSerializableConcreteElement(bad, 1, Lists.immutable.with(good)));
        assertInvalid("Cannot compute a digest of a::b: unpaired surrogate in the name of instance 1: " + escaped,
                newElement(good, InstanceData.newInstanceData(bad, "a::C", null, null, 0, Lists.immutable.empty())));
        assertInvalid("Cannot compute a digest of a::b: unpaired surrogate in the classifier of instance 0: " + escaped,
                newElement(InstanceData.newInstanceData("n", bad, null, null, 0, Lists.immutable.empty())));
        assertInvalid("Cannot compute a digest of a::b: unpaired surrogate in the source id of instance 0: " + escaped,
                newElement(InstanceData.newInstanceData("n", "a::C", new SourceInformation(bad, 1, 1, 1, 1, 1, 1), null, 0, Lists.immutable.empty())));
        assertInvalid("Cannot compute a digest of a::b: unpaired surrogate in the reference id of instance 0: " + escaped,
                newElement(InstanceData.newInstanceData("n", "a::C", null, bad, 0, Lists.immutable.empty())));
        assertInvalid("Cannot compute a digest of a::b: unpaired surrogate in the name of property " + escaped + " of instance 0: " + escaped,
                newElement(InstanceData.newInstanceData("n", "a::C", null, null, 0, Lists.immutable.with(PropertyValues.newPropertyValues(bad, "a::C", Value.newStringValue("x"))))));
        assertInvalid("Cannot compute a digest of a::b: unpaired surrogate in the source type of property 'p' of instance 0: " + escaped,
                newElement(InstanceData.newInstanceData("n", "a::C", null, null, 0, Lists.immutable.with(PropertyValues.newPropertyValues("p", bad, Value.newStringValue("x"))))));
        assertInvalid("Cannot compute a digest of a::b: unpaired surrogate in a value of property 'p' of instance 0: " + escaped,
                newElement(Value.newStringValue(bad)));
        assertInvalid("Cannot compute a digest of a::b: unpaired surrogate in a value of property 'p' of instance 0: " + escaped,
                newElement(Reference.newExternalReference(bad)));
    }

    private static SerializableConcreteElement newExample()
    {
        InstanceData thing = InstanceData.newInstanceData("Example", "test::Thing", new SourceInformation(SOURCE_ID, 1, 1, 1, 7, 4, 1), null, 3, Lists.immutable.with(
                PropertyValues.newPropertyValues("children", "test::Thing", Reference.newInternalReference(1)),
                PropertyValues.newPropertyValues("label", "test::Thing", Value.newStringValue("caf\u00e9"))));
        InstanceData part = InstanceData.newInstanceData(null, "test::Part", new SourceInformation(SOURCE_ID, 2, 3, 2, 3, 3, 40), "test::Example.children[0]", 1, Lists.immutable.with(
                PropertyValues.newPropertyValues("owner", "test::Part", Reference.newInternalReference(0)),
                PropertyValues.newPropertyValues("type", "test::Part", Reference.newExternalReference("meta::pure::metamodel::type::Any")),
                PropertyValues.newPropertyValues("values", "test::Part",
                        Value.newBooleanValue(true),
                        Value.newByteValue((byte) -1),
                        Value.newIntegerValue(300),
                        Value.newIntegerValue(new BigInteger("-1180591620717411303424")),
                        Value.newFloatValue("-0.25"),
                        Value.newDecimalValue("1000"),
                        Value.newDateValue(DateFunctions.newPureDate(2026, 11)),
                        Value.newStrictDateValue(DateFunctions.newPureDate(2026, 11, 20)),
                        Value.newDateTimeValue(DateFunctions.newPureDate(2026, 11, 20, 13, 5, 9, "120")),
                        Value.newLatestDateValue(),
                        Value.newStrictTimeValue(StrictTimeFunctions.newPureStrictTime(8, 30)))));
        return SerializableConcreteElement.newSerializableConcreteElement("test::Example", 1, Lists.immutable.with(thing, part));
    }

    private static SerializableConcreteElement newElement(InstanceData... instances)
    {
        return SerializableConcreteElement.newSerializableConcreteElement("a::b", 1, Lists.immutable.with(instances));
    }

    private static SerializableConcreteElement newElement(ValueOrReference value)
    {
        return newElement(InstanceData.newInstanceData(null, "a::C", null, null, 0, Lists.immutable.with(PropertyValues.newPropertyValues("p", "a::C", value))));
    }

    private static void assertValue(String expected, ValueOrReference value)
    {
        // a value is followed by the ends of its property, its instance, and the element
        String prefix = "0100000004613A3A6202000000010300000001" + "0200000004613A3A4305000000000600000001" + "01000000017002" + "00000004613A3A430300000001";
        Assert.assertEquals(value.toString(), prefix + expected.replace(" ", "") + "000000", encode(newElement(value)));
    }

    private static void assertDigest(String expected, SerializableConcreteElement element)
    {
        Assert.assertEquals(expected, digest(element));
    }

    private static void assertInvalid(String expectedMessage, SerializableConcreteElement element)
    {
        IllegalArgumentException e = Assert.assertThrows(IllegalArgumentException.class, () -> ContentDigest.compute(element));
        Assert.assertEquals(expectedMessage, e.getMessage());
    }

    private static String digest(SerializableConcreteElement element)
    {
        return toHex(ContentDigest.compute(element));
    }

    private static String encode(SerializableConcreteElement element)
    {
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        try (Writer writer = BinaryWriters.newBinaryWriter(stream))
        {
            DigestEncoder.encode(writer, element);
        }
        return toHex(stream.toByteArray());
    }

    private static String toHex(byte[] bytes)
    {
        StringBuilder builder = new StringBuilder(2 * bytes.length);
        for (byte b : bytes)
        {
            builder.append(HEX_DIGITS[(b >>> 4) & 0xF]).append(HEX_DIGITS[b & 0xF]);
        }
        return builder.toString();
    }

    private static byte[] fromHex(String hex)
    {
        byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < bytes.length; i++)
        {
            bytes[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
        }
        return bytes;
    }
}
