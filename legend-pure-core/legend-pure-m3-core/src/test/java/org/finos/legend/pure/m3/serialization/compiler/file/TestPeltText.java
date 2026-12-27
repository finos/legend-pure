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

package org.finos.legend.pure.m3.serialization.compiler.file;

import org.eclipse.collections.api.factory.Lists;
import org.finos.legend.pure.m3.navigation.M3Paths;
import org.finos.legend.pure.m3.serialization.compiler.element.ContentDigest;
import org.finos.legend.pure.m3.serialization.compiler.element.InstanceData;
import org.finos.legend.pure.m3.serialization.compiler.element.PropertyValues;
import org.finos.legend.pure.m3.serialization.compiler.element.Reference;
import org.finos.legend.pure.m3.serialization.compiler.element.SerializableConcreteElement;
import org.finos.legend.pure.m3.serialization.compiler.element.SerializableConcreteElementGenerator;
import org.finos.legend.pure.m3.serialization.compiler.element.Value;
import org.finos.legend.pure.m3.serialization.compiler.element.ValueOrReference;
import org.finos.legend.pure.m3.serialization.compiler.metadata.BackReference;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ConcreteElementMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ElementBackReferenceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ElementExternalReferenceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleBackReferenceIndex;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleExternalReferenceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleFunctionNameMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleManifest;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataGenerator;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleSourceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.SourceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.reference.ReferenceIdProvider;
import org.finos.legend.pure.m3.serialization.compiler.reference.ReferenceIdProviders;
import org.finos.legend.pure.m3.serialization.filesystem.usercodestorage.classpath.ClassLoaderCodeStorage;
import org.finos.legend.pure.m3.serialization.filesystem.usercodestorage.composite.CompositeCodeStorage;
import org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiled;
import org.finos.legend.pure.m4.coreinstance.SourceInformation;
import org.finos.legend.pure.m4.coreinstance.compileState.CompileState;
import org.finos.legend.pure.m4.coreinstance.compileState.CompileStateSet;
import org.finos.legend.pure.m4.coreinstance.primitive.date.DateFunctions;
import org.finos.legend.pure.m4.coreinstance.primitive.strictTime.StrictTimeFunctions;
import org.finos.legend.pure.m4.serialization.grammar.StringEscape;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

import java.math.BigDecimal;
import java.math.BigInteger;

/**
 * Tests {@link PeltTextWriter} and {@link PeltTextReader}. Text in these tests has backquotes in place of double quotes,
 * which would need escaping in Java.
 */
public class TestPeltText extends AbstractPureTestWithCoreCompiled
{
    // This has a value of every kind. Its digest was computed by another implementation, from the binary form.
    private static final String EXAMPLE = text(
            "{",
            "  `kind`: `element`,",
            "  `path`: `test::Example`,",
            "  `referenceIdVersion`: 1,",
            "  `instances`: [",
            "    {",
            "      `name`: `Example`,",
            "      `classifier`: `test::Thing`,",
            "      `sourceInformation`: [`/test/example.pure`, 1, 1, 1, 7, 4, 1],",
            "      `compileStates`: [`PROCESSED`, `VALIDATED`],",
            "      `properties`: [",
            "        {",
            "          `name`: `children`,",
            "          `sourceType`: `test::Thing`,",
            "          `values`: [",
            "            {`internal`: 1}",
            "          ]",
            "        },",
            "        {",
            "          `name`: `label`,",
            "          `sourceType`: `test::Thing`,",
            "          `values`: [",
            "            {`String`: `caf\\u00e9`}",
            "          ]",
            "        }",
            "      ]",
            "    },",
            "    {",
            "      `classifier`: `test::Part`,",
            "      `sourceInformation`: [`/test/example.pure`, 2, 3, 2, 3, 3, 40],",
            "      `referenceId`: `test::Example.children[0]`,",
            "      `compileStates`: [`PROCESSED`],",
            "      `properties`: [",
            "        {",
            "          `name`: `owner`,",
            "          `sourceType`: `test::Part`,",
            "          `values`: [",
            "            {`internal`: 0}",
            "          ]",
            "        },",
            "        {",
            "          `name`: `type`,",
            "          `sourceType`: `test::Part`,",
            "          `values`: [",
            "            {`external`: `meta::pure::metamodel::type::Any`}",
            "          ]",
            "        },",
            "        {",
            "          `name`: `values`,",
            "          `sourceType`: `test::Part`,",
            "          `values`: [",
            "            {`Boolean`: true},",
            "            {`Byte`: -1},",
            "            {`Integer`: `300`},",
            "            {`Integer`: `-1180591620717411303424`},",
            "            {`Float`: `-0.25`},",
            "            {`Decimal`: `1000`},",
            "            {`Date`: `2026-11`},",
            "            {`StrictDate`: `2026-11-20`},",
            "            {`DateTime`: `2026-11-20T13:05:09.120`},",
            "            {`LatestDate`: null},",
            "            {`StrictTime`: `08:30`}",
            "          ]",
            "        }",
            "      ]",
            "    }",
            "  ]",
            "}");
    private static final String EXAMPLE_DIGEST = "bf044c1887dbf1c6315eef971ec0549c8239be5cf368e4b0b93536c01063640b";

    private static final String MANIFEST_EXAMPLE = text(
            "{",
            "  `kind`: `manifest`,",
            "  `module`: `m`,",
            "  `dependencies`: [",
            "    `platform`",
            "  ],",
            "  `elements`: [",
            "    {",
            "      `path`: `m::Example`,",
            "      `classifier`: `meta::pure::metamodel::type::Class`,",
            "      `sourceInformation`: [`/m/example.pure`, 3, 1, 3, 7, 200, 1]",
            "    }",
            "  ]",
            "}");

    private static final String BACK_REFERENCES_EXAMPLE = text(
            "{",
            "  `kind`: `elementBackReferences`,",
            "  `path`: `m::Example`,",
            "  `referenceIdVersion`: 1,",
            "  `instances`: [",
            "    {",
            "      `referenceId`: `m::Example`,",
            "      `backReferences`: [",
            "        {",
            "          `application`: `n::f_Example_1__String_1_.expressionSequence[0]`",
            "        },",
            "        {",
            "          `modelElement`: `n::Diagram`",
            "        },",
            "        {",
            "          `referenceUsage`: {",
            "            `owner`: `n::Other.generalizations[0].general`,",
            "            `property`: `rawType`,",
            "            `offset`: 0",
            "          }",
            "        },",
            "        {",
            "          `referenceUsage`: {",
            "            `owner`: `n::Other.properties['all'].genericType`,",
            "            `property`: `typeArguments`,",
            "            `offset`: 300,",
            "            `sourceInformation`: [`/n/other.pure`, 4, 9, 4, 9, 4, 15]",
            "          }",
            "        },",
            "        {",
            "          `specialization`: `n::Other.generalizations[0]`",
            "        }",
            "      ]",
            "    },",
            "    {",
            "      `referenceId`: `m::Example.properties['name']`,",
            "      `backReferences`: [",
            "        {",
            "          `propertyFromAssociation`: `n::Link.properties['example']`",
            "        },",
            "        {",
            "          `qualifiedPropertyFromAssociation`: `n::Link.qualifiedProperties[id='examples()']`",
            "        }",
            "      ]",
            "    }",
            "  ]",
            "}");

    @BeforeClass
    public static void setUpRuntime()
    {
        setUpRuntime(getFunctionExecution(), new CompositeCodeStorage(new ClassLoaderCodeStorage(getCodeRepositories())), getExtra());
    }

    // Every kind of content

    @Test
    public void testElement()
    {
        String sourceId = "/test/example.pure";
        InstanceData example = InstanceData.newInstanceData("Example", "test::Thing", new SourceInformation(sourceId, 1, 1, 1, 7, 4, 1), null, CompileStateSet.toBitSet(CompileState.PROCESSED, CompileState.VALIDATED), Lists.immutable.with(
                PropertyValues.newPropertyValues("children", "test::Thing", Reference.newInternalReference(1)),
                PropertyValues.newPropertyValues("label", "test::Thing", Value.newStringValue("caf\u00e9"))));
        InstanceData part = InstanceData.newInstanceData(null, "test::Part", new SourceInformation(sourceId, 2, 3, 2, 3, 3, 40), "test::Example.children[0]", CompileStateSet.toBitSet(CompileState.PROCESSED), Lists.immutable.with(
                PropertyValues.newPropertyValues("owner", "test::Part", Reference.newInternalReference(0)),
                PropertyValues.newPropertyValues("type", "test::Part", Reference.newExternalReference(M3Paths.Any)),
                PropertyValues.newPropertyValues("values", "test::Part",
                        Value.newBooleanValue(true),
                        Value.newByteValue((byte) -1),
                        Value.newIntegerValue(300),
                        Value.newIntegerValue(new BigInteger("-1180591620717411303424")),
                        Value.newFloatValue(new BigDecimal("-0.25")),
                        Value.newDecimalValue(new BigDecimal("1000")),
                        Value.newDateValue(DateFunctions.newPureDate(2026, 11)),
                        Value.newStrictDateValue(DateFunctions.newPureDate(2026, 11, 20)),
                        Value.newDateTimeValue(DateFunctions.newPureDate(2026, 11, 20, 13, 5, 9, "120")),
                        Value.newLatestDateValue(),
                        Value.newStrictTimeValue(StrictTimeFunctions.newPureStrictTime(8, 30)))));
        assertText(EXAMPLE, SerializableConcreteElement.newSerializableConcreteElement("test::Example", 1, Lists.immutable.with(example, part)));

        StringBuilder digest = new StringBuilder(64);
        for (byte b : ContentDigest.compute((SerializableConcreteElement) PeltTextReader.read(EXAMPLE)))
        {
            digest.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        }
        Assert.assertEquals(EXAMPLE_DIGEST, digest.toString());
    }

    @Test
    public void testManifest()
    {
        assertText(MANIFEST_EXAMPLE, ModuleManifest.builder("m")
                .withDependency("platform")
                .withElement(new ConcreteElementMetadata("m::Example", M3Paths.Class, new SourceInformation("/m/example.pure", 3, 1, 3, 7, 200, 1)))
                .build());
        assertText(
                text("{",
                        "  `kind`: `manifest`,",
                        "  `module`: `empty`,",
                        "  `dependencies`: [],",
                        "  `elements`: []",
                        "}"),
                ModuleManifest.builder("empty").build());
    }

    @Test
    public void testSourceMetadata()
    {
        assertText(
                text("{",
                        "  `kind`: `sourceMetadata`,",
                        "  `module`: `m`,",
                        "  `sources`: [",
                        "    {",
                        "      `sourceId`: `/m/a.pure`,",
                        "      `sections`: [",
                        "        {",
                        "          `parser`: `Pure`,",
                        "          `elements`: [",
                        "            `m::B`,",
                        "            `m::A`",
                        "          ]",
                        "        },",
                        "        {",
                        "          `parser`: `Mapping`,",
                        "          `elements`: []",
                        "        }",
                        "      ]",
                        "    },",
                        "    {",
                        "      `sourceId`: `/m/b.pure`,",
                        "      `sections`: []",
                        "    }",
                        "  ]",
                        "}"),
                ModuleSourceMetadata.builder("m")
                        .withSource(SourceMetadata.builder().withSourceId("/m/a.pure").withSection("Pure", "m::B", "m::A").withSection("Mapping").build())
                        .withSource(SourceMetadata.builder().withSourceId("/m/b.pure").build())
                        .build());
    }

    @Test
    public void testExternalReferenceMetadata()
    {
        assertText(
                text("{",
                        "  `kind`: `externalReferences`,",
                        "  `module`: `m`,",
                        "  `referenceIdVersion`: 1,",
                        "  `elements`: [",
                        "    {",
                        "      `path`: `m::A`,",
                        "      `references`: [",
                        "        `Root`,",
                        "        `n::Other`",
                        "      ]",
                        "    },",
                        "    {",
                        "      `path`: `m::B`,",
                        "      `references`: []",
                        "    }",
                        "  ]",
                        "}"),
                ModuleExternalReferenceMetadata.builder()
                        .withModuleName("m")
                        .withReferenceIdVersion(1)
                        .withElementExternalReferenceMetadata(ElementExternalReferenceMetadata.builder().withElementPath("m::A").withExternalReferences("Root", "n::Other").build())
                        .withElementExternalReferenceMetadata(ElementExternalReferenceMetadata.builder().withElementPath("m::B").build())
                        .build());
    }

    @Test
    public void testElementBackReferenceMetadata()
    {
        assertText(BACK_REFERENCES_EXAMPLE, ElementBackReferenceMetadata.builder("m::Example")
                .withReferenceIdVersion(1)
                .withInstanceBackReferenceMetadata("m::Example",
                        BackReference.newApplication("n::f_Example_1__String_1_.expressionSequence[0]"),
                        BackReference.newModelElement("n::Diagram"),
                        BackReference.newReferenceUsage("n::Other.generalizations[0].general", "rawType", 0),
                        BackReference.newReferenceUsage("n::Other.properties['all'].genericType", "typeArguments", 300, new SourceInformation("/n/other.pure", 4, 9, 4, 9, 4, 15)),
                        BackReference.newSpecialization("n::Other.generalizations[0]"))
                .withInstanceBackReferenceMetadata("m::Example.properties['name']",
                        BackReference.newPropertyFromAssociation("n::Link.properties['example']"),
                        BackReference.newQualifiedPropertyFromAssociation("n::Link.qualifiedProperties[id='examples()']"))
                .build());
    }

    @Test
    public void testBackReferenceIndex()
    {
        assertText(
                text("{",
                        "  `kind`: `backReferenceIndex`,",
                        "  `module`: `m`,",
                        "  `elements`: [",
                        "    `m::A`,",
                        "    `n::Other`",
                        "  ]",
                        "}"),
                ModuleBackReferenceIndex.builder().withModuleName("m").addElementPath("m::A").addElementPath("n::Other").build());
    }

    @Test
    public void testFunctionNameMetadata()
    {
        assertText(
                text("{",
                        "  `kind`: `functionNames`,",
                        "  `module`: `m`,",
                        "  `functionNames`: [",
                        "    {",
                        "      `name`: `f`,",
                        "      `functions`: [",
                        "        `m::f_Integer_1__String_1_`,",
                        "        `m::f__String_1_`",
                        "      ]",
                        "    },",
                        "    {",
                        "      `name`: `g`,",
                        "      `functions`: [",
                        "        `m::g__String_1_`",
                        "      ]",
                        "    }",
                        "  ]",
                        "}"),
                ModuleFunctionNameMetadata.builder()
                        .withModuleName("m")
                        .withFunctionsByName("f", Lists.immutable.with("m::f__String_1_", "m::f_Integer_1__String_1_"))
                        .withFunctionsByName("g", Lists.immutable.with("m::g__String_1_"))
                        .build());
    }

    @Test
    public void testPlatform()
    {
        ReferenceIdProvider referenceIdProvider = ReferenceIdProviders.builder().withProcessorSupport(processorSupport).withAvailableExtensions().build().provider();
        ModuleMetadata platform = ModuleMetadataGenerator.fromPureRuntime(runtime).generateModuleMetadata("platform");
        Assert.assertTrue(platform.getManifest().getElementCount() > 0);
        platform.getManifest().forEachElement(element -> assertRoundTrip(SerializableConcreteElementGenerator.generate(runtime.getCoreInstance(element.getPath()), referenceIdProvider, processorSupport)));
        assertRoundTrip(platform.getManifest());
        assertRoundTrip(platform.getSourceMetadata());
        assertRoundTrip(platform.getExternalReferenceMetadata());
        platform.getBackReferenceMetadata().getBackReferences().forEach(TestPeltText::assertRoundTrip);
        assertRoundTrip(ModuleBackReferenceIndex.fromBackReferenceMetadata(platform.getBackReferenceMetadata()));
        assertRoundTrip(platform.getFunctionNameMetadata());
    }

    // Every kind of value

    @Test
    public void testStrings()
    {
        assertValue("{`String`: ``}", Value.newStringValue(""));
        assertValue("{`String`: `a 'b' /c/`}", Value.newStringValue("a 'b' /c/"));
        assertValue("{`String`: `\\`\\\\\\b\\f\\n\\r\\t`}", Value.newStringValue("\"\\\b\f\n\r\t"));
        assertValue("{`String`: `\\u0000\\u000b\\u001f ~\u007f\\u0080\\u00e9\\u2028\\uffff`}", Value.newStringValue("\0\u000b\u001f ~\u007f\u0080\u00e9\u2028\uffff"));
        // Avestan letter A
        assertValue("{`String`: `\\ud802\\udf00`}", Value.newStringValue("\ud802\udf00"));
        assertValue("{`external`: `m::A.p['\\u00e9']`}", Reference.newExternalReference("m::A.p['\u00e9']"));
    }

    @Test
    public void testNumbers()
    {
        assertValue("{`Byte`: -128}", Value.newByteValue(Byte.MIN_VALUE));
        assertValue("{`Byte`: 127}", Value.newByteValue(Byte.MAX_VALUE));

        assertValue("{`Integer`: `0`}", Value.newIntegerValue(0));
        assertValue("{`Integer`: `-2147483648`}", Value.newIntegerValue(Integer.MIN_VALUE));
        assertValue("{`Integer`: `2147483648`}", Value.newIntegerValue(2147483648L));
        assertValue("{`Integer`: `9223372036854775807`}", Value.newIntegerValue(Long.MAX_VALUE));
        assertValue("{`Integer`: `9223372036854775808`}", Value.newIntegerValue(new BigInteger("9223372036854775808")));

        assertValue("{`Float`: `0.0`}", Value.newFloatValue(new BigDecimal("0.0")));
        assertValue("{`Float`: `1000.0`}", Value.newFloatValue(new BigDecimal("1000.0")));
        assertValue("{`Float`: `-7.05`}", Value.newFloatValue(new BigDecimal("-7.05")));
        assertValue("{`Float`: `0.00000000000000000001`}", Value.newFloatValue(new BigDecimal("0.00000000000000000001")));

        assertValue("{`Decimal`: `0`}", Value.newDecimalValue(new BigDecimal("0")));
        assertValue("{`Decimal`: `0.00`}", Value.newDecimalValue(new BigDecimal("0.00")));
        assertValue("{`Decimal`: `0E5`}", Value.newDecimalValue(new BigDecimal(BigInteger.ZERO, -5)));
        assertValue("{`Decimal`: `7.50`}", Value.newDecimalValue(new BigDecimal("7.50")));
        assertValue("{`Decimal`: `-0.0000000001`}", Value.newDecimalValue(new BigDecimal("-0.0000000001")));
        assertValue("{`Decimal`: `-15E2`}", Value.newDecimalValue(new BigDecimal(BigInteger.valueOf(-15), -2)));
        assertValue("{`Decimal`: `1E2147483648`}", Value.newDecimalValue(new BigDecimal(BigInteger.ONE, Integer.MIN_VALUE)));

        // the text does not depend on the Java type that holds an Integer
        Assert.assertEquals(elementText("{`Integer`: `5`}"), PeltTextWriter.write(newElement(Value.newIntegerValue(5L))));
        Assert.assertEquals(elementText("{`Integer`: `5`}"), PeltTextWriter.write(newElement(Value.newIntegerValue(BigInteger.valueOf(5)))));
    }

    @Test
    public void testDatesAndTimes()
    {
        assertValue("{`Date`: `2026`}", Value.newDateValue(DateFunctions.newPureDate(2026)));
        assertValue("{`Date`: `0`}", Value.newDateValue(DateFunctions.newPureDate(0)));
        assertValue("{`Date`: `-44-03`}", Value.newDateValue(DateFunctions.newPureDate(-44, 3)));
        assertValue("{`Date`: `12026-01`}", Value.newDateValue(DateFunctions.newPureDate(12026, 1)));
        assertValue("{`Date`: `2026-01-02T03`}", Value.newDateValue(DateFunctions.newPureDate(2026, 1, 2, 3)));
        assertValue("{`StrictDate`: `800-12-31`}", Value.newStrictDateValue(DateFunctions.newPureDate(800, 12, 31)));
        assertValue("{`DateTime`: `2026-01-02T03`}", Value.newDateTimeValue(DateFunctions.newPureDate(2026, 1, 2, 3)));
        assertValue("{`DateTime`: `2026-01-02T03:04`}", Value.newDateTimeValue(DateFunctions.newPureDate(2026, 1, 2, 3, 4)));
        assertValue("{`DateTime`: `2026-01-02T03:04:05`}", Value.newDateTimeValue(DateFunctions.newPureDate(2026, 1, 2, 3, 4, 5)));
        assertValue("{`DateTime`: `2026-01-02T03:04:05.0`}", Value.newDateTimeValue(DateFunctions.newPureDate(2026, 1, 2, 3, 4, 5, "0")));
        assertValue("{`DateTime`: `2026-01-02T03:04:05.0670`}", Value.newDateTimeValue(DateFunctions.newPureDate(2026, 1, 2, 3, 4, 5, "0670")));

        assertValue("{`StrictTime`: `23:59`}", Value.newStrictTimeValue(StrictTimeFunctions.newPureStrictTime(23, 59)));
        assertValue("{`StrictTime`: `01:02:03`}", Value.newStrictTimeValue(StrictTimeFunctions.newPureStrictTime(1, 2, 3)));
        assertValue("{`StrictTime`: `01:02:03.040`}", Value.newStrictTimeValue(StrictTimeFunctions.newPureStrictTime(1, 2, 3, "040")));
    }

    @Test
    public void testOptionalAndEmpty()
    {
        assertText(
                text("{",
                        "  `kind`: `element`,",
                        "  `path`: `Root`,",
                        "  `referenceIdVersion`: -1,",
                        "  `instances`: [",
                        "    {",
                        "      `classifier`: `Package`,",
                        "      `compileStates`: [],",
                        "      `properties`: []",
                        "    },",
                        "    {",
                        "      `name`: ``,",
                        "      `classifier`: `Package`,",
                        "      `referenceId`: ``,",
                        "      `compileStates`: [`VALIDATED`, `COMPILE_EVENT_EXTRA_STATE_1`, `COMPILE_EVENT_EXTRA_STATE_2`, `COMPILE_EVENT_EXTRA_STATE_3`, `COMPILE_EVENT_EXTRA_STATE_4`],",
                        "      `properties`: [",
                        "        {",
                        "          `name`: `p`,",
                        "          `sourceType`: `Package`,",
                        "          `values`: []",
                        "        }",
                        "      ]",
                        "    }",
                        "  ]",
                        "}"),
                SerializableConcreteElement.newSerializableConcreteElement("Root", -1, Lists.immutable.with(
                        InstanceData.newInstanceData(null, "Package", null, null, 0, Lists.immutable.empty()),
                        InstanceData.newInstanceData("", "Package", null, "", 62, Lists.immutable.with(PropertyValues.newPropertyValues("p", "Package", Lists.immutable.empty()))))));
    }

    // Reading

    @Test
    public void testLayoutAndKeyOrderDoNotMatter()
    {
        for (String example : new String[]{EXAMPLE, MANIFEST_EXAMPLE, BACK_REFERENCES_EXAMPLE})
        {
            Object content = PeltTextReader.read(example);
            Assert.assertEquals(content, PeltTextReader.read(example.replaceAll("\n *", "")));
            Assert.assertEquals(content, PeltTextReader.read(example.replace("\n", "\r\n\t")));
        }
        Assert.assertEquals(
                PeltTextReader.read(MANIFEST_EXAMPLE),
                PeltTextReader.read(text("{`elements`: [{`sourceInformation`: [`/m/example.pure`, 3, 1, 3, 7, 200, 1], `classifier`: `meta::pure::metamodel::type::Class`, `path`: `m::Example`}], `dependencies`: [`platform`], `module`: `m`, `kind`: `manifest`}")));
        // strings can have any JSON escapes, or none
        assertRead(Value.newStringValue("/\u00e9\ud802\udf00"), "{`String`: `\\/\u00e9\\uD802\\udf00`}");
    }

    @Test
    public void testReadInvalidJson()
    {
        for (String text : new String[]{"{", "{`kind`: `backReferenceIndex`, `module`: `m`, `elements`: []} 1", "{'kind': 'element'}", "{`kind`: `backReferenceIndex`, `module`: `m`, `module`: `m`, `elements`: []}"})
        {
            IllegalArgumentException e = Assert.assertThrows(text, IllegalArgumentException.class, () -> PeltTextReader.read(text(text)));
            Assert.assertTrue(e.getMessage(), e.getMessage().startsWith("Cannot read PELT content from text: invalid JSON: "));
        }
    }

    @Test
    public void testReadInvalidContent()
    {
        assertInvalid("expected an object, got nothing", "");
        assertInvalid("expected an object, got an array of size 0", "[]");
        assertInvalid("missing key: 'kind'", "{}");
        assertInvalid("expected a string at kind, got 1", "{`kind`: 1}");
        assertInvalid("unknown kind of content: 'other'", "{`kind`: `other`}");

        assertInvalid("missing key: 'path'", "{`kind`: `element`, `referenceIdVersion`: 1, `instances`: []}");
        assertInvalid("unknown key: 'module'", "{`kind`: `element`, `path`: `a::B`, `module`: `m`, `referenceIdVersion`: 1, `instances`: []}");
        assertInvalid("expected a 32-bit integer at referenceIdVersion, got 1.0", "{`kind`: `element`, `path`: `a::B`, `referenceIdVersion`: 1.0, `instances`: []}");
        assertInvalid("expected a 32-bit integer at referenceIdVersion, got 2147483648", "{`kind`: `element`, `path`: `a::B`, `referenceIdVersion`: 2147483648, `instances`: []}");
        assertInvalid("expected an array at instances, got an object with 0 keys", "{`kind`: `element`, `path`: `a::B`, `referenceIdVersion`: 1, `instances`: {}}");
        assertInvalid("expected an array with at least one item at instances, got an array of size 0", "{`kind`: `element`, `path`: `a::B`, `referenceIdVersion`: 1, `instances`: []}");

        assertInvalidInstance("missing key at instances[0]: 'classifier'", "`compileStates`: [], `properties`: []");
        assertInvalidInstance("expected a string at instances[0].name, got null", "`name`: null, `classifier`: `A`, `compileStates`: [], `properties`: []");
        assertInvalidInstance("expected an array of a source id and six numbers at instances[0].sourceInformation, got an array of size 6", "`classifier`: `A`, `sourceInformation`: [`a.pure`, 1, 1, 1, 1, 1], `compileStates`: [], `properties`: []");
        assertInvalidInstance("unknown compile state at instances[0].compileStates[1]: 'OTHER'", "`classifier`: `A`, `compileStates`: [`PROCESSED`, `OTHER`], `properties`: []");
        assertInvalidInstance("item out of order at instances[0].compileStates[1]: 'PROCESSED'", "`classifier`: `A`, `compileStates`: [`VALIDATED`, `PROCESSED`], `properties`: []");
        assertInvalidInstance("duplicate item at instances[0].compileStates[1]: 'PROCESSED'", "`classifier`: `A`, `compileStates`: [`PROCESSED`, `PROCESSED`], `properties`: []");
        assertInvalidInstance("missing key at instances[0].properties[0]: 'values'", "`classifier`: `A`, `compileStates`: [], `properties`: [{`name`: `p`, `sourceType`: `A`}]");
    }

    @Test
    public void testReadInvalidValues()
    {
        assertInvalidValue("expected an object with one key", ", got an object with 0 keys", "{}");
        assertInvalidValue("expected an object with one key", ", got an object with 2 keys", "{`Byte`: 1, `Integer`: `1`}");
        assertInvalidValue("unknown kind of value", ": 'integer'", "{`integer`: `1`}");

        assertInvalidValue("internal", "invalid internal id", ": '-1'", "{`internal`: -1}");
        assertInvalidValue("internal", "invalid internal id", ": '1'", "{`internal`: 1}");
        assertInvalidValue("external", "expected a string", ", got 1", "{`external`: 1}");
        assertInvalidValue("Boolean", "expected true or false", ", got \"true\"", "{`Boolean`: `true`}");
        assertInvalidValue("Byte", "invalid Byte", ": '128'", "{`Byte`: 128}");
        assertInvalidValue("LatestDate", "expected null", ", got \"latest\"", "{`LatestDate`: `latest`}");
        assertInvalidValue("String", "expected a string", ", got null", "{`String`: null}");
        assertInvalidValue("String", "unpaired surrogate", ": 'a\\uD802'", "{`String`: `a\\ud802`}");
        assertInvalidValue("Integer", "expected a string", ", got 1", "{`Integer`: 1}");

        for (String numeral : new String[]{"", "-", "-0", "+1", "01", "1.0", "1E3", " 1", "1 ", "0x1", "\u0661"})
        {
            assertInvalidNumeral("Integer", numeral);
        }
        for (String numeral : new String[]{"", "1", "1.", ".5", "-0.0", "+1.5", "01.5", "7.50", "7.00", "1.0E3", "1.5f", "NaN", "\u0661.5"})
        {
            assertInvalidNumeral("Float", numeral);
        }
        for (String numeral : new String[]{"", "1.", ".5", "-0", "-0.00", "-0E5", "+1", "007.5", "1e3", "1E0", "1E03", "1E+3", "1E-3", "1.5E3", "1D"})
        {
            assertInvalidNumeral("Decimal", numeral);
        }
        assertInvalidValue("Decimal", "invalid value", ": Scale of Pure Decimal is not a signed 32-bit integer: '1E2147483649'", "{`Decimal`: `1E2147483649`}");

        for (String date : new String[]{"", "02026", "-0", "+2026", "2026-1", "2026-011", "2026-11-1", "2026-11-20T", "2026-11-20 13", "2026-11-20T13:5", "2026-11-20T13:05:09.", "2026-11-20T13:05:09.120+0000", "2026-11-20T13.5"})
        {
            assertInvalidValue("DateTime", "not a date", ": '" + date + "'", "{`DateTime`: `" + date + "`}");
        }
        assertInvalidValue("Date", "invalid value", ": Invalid month: 13", "{`Date`: `2026-13`}");
        assertInvalidValue("StrictDate", "invalid value", ": Invalid day: 2026-2-29", "{`StrictDate`: `2026-02-29`}");
        assertInvalidValue("Date", "invalid value", ": For input string: \"2147483648\"", "{`Date`: `2147483648`}");

        for (String time : new String[]{"", "8:30", "08", "08:30:", "08:30:1", "08:30.5", "008:30"})
        {
            assertInvalidValue("StrictTime", "not a time", ": '" + time + "'", "{`StrictTime`: `" + time + "`}");
        }
        assertInvalidValue("StrictTime", "invalid value", ": Invalid hour: 24", "{`StrictTime`: `24:00`}");
    }

    @Test
    public void testReadInvalidMetadata()
    {
        // The metadata builders sort these and drop duplicates, so the reader has to catch them
        assertInvalid("item out of order at dependencies[1]: 'a'", "{`kind`: `manifest`, `module`: `m`, `dependencies`: [`b`, `a`], `elements`: []}");
        assertInvalid("duplicate item at dependencies[1]: 'a'", "{`kind`: `manifest`, `module`: `m`, `dependencies`: [`a`, `a`], `elements`: []}");
        String element = "`classifier`: `C`, `sourceInformation`: [`/m/a.pure`, 1, 1, 1, 1, 1, 1]}";
        assertInvalid("item out of order at elements[1]: 'm::A'", "{`kind`: `manifest`, `module`: `m`, `dependencies`: [], `elements`: [{`path`: `m::B`, " + element + ", {`path`: `m::A`, " + element + "]}");
        assertInvalid("duplicate item at elements[1]: 'm::B'", "{`kind`: `manifest`, `module`: `m`, `dependencies`: [], `elements`: [{`path`: `m::B`, " + element + ", {`path`: `m::B`, " + element + "]}");
        assertInvalid("item out of order at sources[1]: '/m/a.pure'", "{`kind`: `sourceMetadata`, `module`: `m`, `sources`: [{`sourceId`: `/m/b.pure`, `sections`: []}, {`sourceId`: `/m/a.pure`, `sections`: []}]}");
        assertInvalid("duplicate item at elements[1]: 'm::A'", "{`kind`: `externalReferences`, `module`: `m`, `referenceIdVersion`: 1, `elements`: [{`path`: `m::A`, `references`: []}, {`path`: `m::A`, `references`: []}]}");
        assertInvalid("item out of order at elements[0].references[1]: 'n::A'", "{`kind`: `externalReferences`, `module`: `m`, `referenceIdVersion`: 1, `elements`: [{`path`: `m::A`, `references`: [`n::B`, `n::A`]}]}");
        assertInvalid("item out of order at elements[1]: 'A'", "{`kind`: `backReferenceIndex`, `module`: `m`, `elements`: [`B`, `A`]}");
        assertInvalid("item out of order at functionNames[1]: 'f'", "{`kind`: `functionNames`, `module`: `m`, `functionNames`: [{`name`: `g`, `functions`: []}, {`name`: `f`, `functions`: []}]}");
        assertInvalid("duplicate item at functionNames[0].functions[1]: 'm::f'", "{`kind`: `functionNames`, `module`: `m`, `functionNames`: [{`name`: `f`, `functions`: [`m::f`, `m::f`]}]}");

        assertInvalidBackReferences("expected an array with at least one item at instances[0].backReferences, got an array of size 0", "");
        assertInvalidBackReferences("item out of order at instances[0].backReferences[1]: 'Application{functionExpression=a}'", "{`modelElement`: `a`}, {`application`: `a`}");
        assertInvalidBackReferences("duplicate item at instances[0].backReferences[1]: 'Application{functionExpression=a}'", "{`application`: `a`}, {`application`: `a`}");
        assertInvalidBackReferences("unknown kind of back reference at instances[0].backReferences[0]: 'other'", "{`other`: `a`}");
        assertInvalidBackReferences("missing key at instances[0].backReferences[0].referenceUsage: 'offset'", "{`referenceUsage`: {`owner`: `a`, `property`: `p`}}");
        String instance = "{`referenceId`: `m::A`, `backReferences`: [{`application`: `a`}]}";
        assertInvalid("duplicate item at instances[1]: 'm::A'", "{`kind`: `elementBackReferences`, `path`: `m::A`, `referenceIdVersion`: 1, `instances`: [" + instance + ", " + instance + "]}");

        assertInvalid("invalid value at elements[0]: Invalid source information for m::A", "{`kind`: `manifest`, `module`: `m`, `dependencies`: [], `elements`: [{`path`: `m::A`, `classifier`: `C`, `sourceInformation`: [`/m/a.pure`, 2, 1, 1, 1, 1, 1]}]}");
        assertInvalid("invalid value: Invalid source in module 'm': /n/a.pure", "{`kind`: `sourceMetadata`, `module`: `m`, `sources`: [{`sourceId`: `/n/a.pure`, `sections`: []}]}");
    }

    // Writing

    @Test
    public void testWriteInvalidContent()
    {
        assertUnwritable("Not the content of a PELT file: null", null);
        assertUnwritable("Not the content of a PELT file: java.lang.String", "element");

        String valueLocation = " at instances[0].properties[0].values[0]";
        assertUnwritable("Cannot write test::Element as text: invalid internal id" + valueLocation + ".internal: 1", newElement(Reference.newInternalReference(1)));
        assertUnwritable("Cannot write test::Element as text: invalid internal id" + valueLocation + ".internal: -1", newElement(Reference.newInternalReference(-1)));
        assertUnwritable("Cannot write test::Element as text: non-canonical Float" + valueLocation + ".Float: 7.50", newElement(Value.newFloatValue(new BigDecimal("7.50"))));
        assertUnwritable("Cannot write test::Element as text: unpaired surrogate" + valueLocation + ".String: 'a\\uD802'", newElement(Value.newStringValue("a\uD802")));

        assertUnwritable("Cannot write test::Element as text: unknown compile state at instances[0].compileStates: 0x41", SerializableConcreteElement.newSerializableConcreteElement("test::Element", 1, Lists.immutable.with(
                InstanceData.newInstanceData("Element", "test::Type", null, null, 0x41, Lists.immutable.empty()))));
        assertUnwritable("Cannot write m as text: unpaired surrogate at dependencies[1]: '\\uDF00'", ModuleManifest.builder("m").withDependencies("a", "\uDF00").build());
    }

    private static String text(String... lines)
    {
        return String.join("\n", lines).replace('`', '"') + "\n";
    }

    private static void assertText(String expectedText, Object content)
    {
        Assert.assertEquals(expectedText, PeltTextWriter.write(content));
        Assert.assertEquals(content, PeltTextReader.read(expectedText));
    }

    private static void assertRoundTrip(Object content)
    {
        String text = PeltTextWriter.write(content);
        Assert.assertEquals(content, PeltTextReader.read(text));
        Assert.assertTrue(text, text.chars().allMatch(c -> (c == '\n') || ((' ' <= c) && (c <= 0x7F))));
    }

    private static void assertValue(String expectedText, ValueOrReference value)
    {
        assertText(elementText(expectedText), newElement(value));
    }

    private static void assertRead(ValueOrReference expectedValue, String text)
    {
        Assert.assertEquals(newElement(expectedValue), PeltTextReader.read(elementText(text)));
    }

    private static SerializableConcreteElement newElement(ValueOrReference value)
    {
        return SerializableConcreteElement.newSerializableConcreteElement("test::Element", 1, Lists.immutable.with(
                InstanceData.newInstanceData("Element", "test::Type", null, null, 0, Lists.immutable.with(PropertyValues.newPropertyValues("p", "test::Type", value)))));
    }

    private static String elementText(String valueText)
    {
        return text(
                "{",
                "  `kind`: `element`,",
                "  `path`: `test::Element`,",
                "  `referenceIdVersion`: 1,",
                "  `instances`: [",
                "    {",
                "      `name`: `Element`,",
                "      `classifier`: `test::Type`,",
                "      `compileStates`: [],",
                "      `properties`: [",
                "        {",
                "          `name`: `p`,",
                "          `sourceType`: `test::Type`,",
                "          `values`: [",
                "            " + valueText,
                "          ]",
                "        }",
                "      ]",
                "    }",
                "  ]",
                "}");
    }

    private static void assertInvalid(String expectedMessage, String text)
    {
        IllegalArgumentException e = Assert.assertThrows(text, IllegalArgumentException.class, () -> PeltTextReader.read(text(text)));
        Assert.assertEquals("Cannot read PELT content from text: " + expectedMessage, e.getMessage());
    }

    private static void assertInvalidInstance(String expectedMessage, String instanceText)
    {
        assertInvalid(expectedMessage, "{`kind`: `element`, `path`: `a::B`, `referenceIdVersion`: 1, `instances`: [{" + instanceText + "}]}");
    }

    private static void assertInvalidBackReferences(String expectedMessage, String backReferencesText)
    {
        assertInvalid(expectedMessage, "{`kind`: `elementBackReferences`, `path`: `m::A`, `referenceIdVersion`: 1, `instances`: [{`referenceId`: `m::A`, `backReferences`: [" + backReferencesText + "]}]}");
    }

    private static void assertInvalidNumeral(String kind, String numeral)
    {
        assertInvalidValue(kind, "not a canonical " + kind, ": '" + StringEscape.escape(numeral) + "'", "{`" + kind + "`: `" + numeral + "`}");
    }

    private static void assertInvalidValue(String expectedProblem, String expectedDetail, String valueText)
    {
        assertInvalid(expectedProblem + " at instances[0].properties[0].values[0]" + expectedDetail, elementText(valueText));
    }

    private static void assertInvalidValue(String expectedKind, String expectedProblem, String expectedDetail, String valueText)
    {
        assertInvalid(expectedProblem + " at instances[0].properties[0].values[0]." + expectedKind + expectedDetail, elementText(valueText));
    }

    private static void assertUnwritable(String expectedMessage, Object content)
    {
        IllegalArgumentException e = Assert.assertThrows(IllegalArgumentException.class, () -> PeltTextWriter.write(content));
        Assert.assertEquals(expectedMessage, e.getMessage());
    }
}
