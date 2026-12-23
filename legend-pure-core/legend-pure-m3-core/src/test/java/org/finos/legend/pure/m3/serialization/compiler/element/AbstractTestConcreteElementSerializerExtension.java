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

package org.finos.legend.pure.m3.serialization.compiler.element;

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.list.ImmutableList;
import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.list.primitive.MutableIntList;
import org.eclipse.collections.api.map.MapIterable;
import org.eclipse.collections.api.map.MutableMap;
import org.eclipse.collections.api.map.primitive.IntObjectMap;
import org.eclipse.collections.api.map.primitive.MutableIntObjectMap;
import org.eclipse.collections.api.map.primitive.MutableObjectIntMap;
import org.eclipse.collections.api.map.primitive.ObjectIntMap;
import org.eclipse.collections.impl.factory.primitive.IntLists;
import org.eclipse.collections.impl.factory.primitive.IntObjectMaps;
import org.eclipse.collections.impl.factory.primitive.ObjectIntMaps;
import org.eclipse.collections.impl.list.primitive.IntInterval;
import org.finos.legend.pure.m3.navigation.M3Paths;
import org.finos.legend.pure.m3.navigation.M3Properties;
import org.finos.legend.pure.m3.navigation.M3PropertyPaths;
import org.finos.legend.pure.m3.navigation.PackageableElement.PackageableElement;
import org.finos.legend.pure.m3.navigation.PrimitiveUtilities;
import org.finos.legend.pure.m3.navigation.property.Property;
import org.finos.legend.pure.m3.serialization.compiler.reference.AbstractReferenceTest;
import org.finos.legend.pure.m3.serialization.compiler.reference.ReferenceIdProviders;
import org.finos.legend.pure.m3.serialization.compiler.reference.ReferenceIdResolver;
import org.finos.legend.pure.m3.serialization.compiler.reference.ReferenceIdResolvers;
import org.finos.legend.pure.m3.serialization.compiler.strings.StringIndexer;
import org.finos.legend.pure.m3.serialization.filesystem.repository.CodeRepository;
import org.finos.legend.pure.m3.serialization.filesystem.usercodestorage.classpath.ClassLoaderCodeStorage;
import org.finos.legend.pure.m3.serialization.filesystem.usercodestorage.composite.CompositeCodeStorage;
import org.finos.legend.pure.m3.serialization.runtime.PureRuntime;
import org.finos.legend.pure.m3.serialization.runtime.PureRuntimeBuilder;
import org.finos.legend.pure.m3.tools.GraphTools;
import org.finos.legend.pure.m4.ModelRepository;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.finos.legend.pure.m4.coreinstance.SourceInformation;
import org.finos.legend.pure.m4.coreinstance.primitive.date.DateFunctions;
import org.finos.legend.pure.m4.coreinstance.primitive.strictTime.StrictTimeFunctions;
import org.finos.legend.pure.m4.exception.PureCompilationException;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.function.Function;

public abstract class AbstractTestConcreteElementSerializerExtension extends AbstractReferenceTest
{
    private ConcreteElementSerializerExtension extension;
    private ConcreteElementSerializer serializer;
    private ConcreteElementDeserializer deserializer;
    private ReferenceIdProviders referenceIdProviders;
    private ReferenceIdResolvers referenceIdResolvers;
    private MapIterable<String, ImmutableList<String>> backRefProperties;

    @Before
    public void setUpExtension()
    {
        this.extension = getExtension();
        this.referenceIdProviders = ReferenceIdProviders.builder().withAvailableExtensions().withProcessorSupport(processorSupport).build();
        this.referenceIdResolvers = ReferenceIdResolvers.builder().withAvailableExtensions().withPackagePathResolver(processorSupport::package_getByUserPath).build();
        this.serializer = ConcreteElementSerializer.builder(processorSupport).withExtension(this.extension).withReferenceIdProviders(this.referenceIdProviders).build();
        this.deserializer = ConcreteElementDeserializer.builder().withExtension(this.extension).build();
        this.backRefProperties = M3PropertyPaths.BACK_REFERENCE_PROPERTY_PATHS
                .groupByUniqueKey(ImmutableList::getLast, Maps.mutable.ofInitialCapacity(M3PropertyPaths.BACK_REFERENCE_PROPERTY_PATHS.size() + 1))
                .withKeyValue(M3Properties.children, M3PropertyPaths.children)
                .asUnmodifiable();
    }

    @Test
    public void testVersions()
    {
        int expectedVersion = this.extension.version();

        Assert.assertEquals(expectedVersion, this.serializer.getDefaultVersion());
        Assert.assertTrue(this.serializer.isVersionAvailable(expectedVersion));

        MutableIntList versions = IntLists.mutable.empty();
        this.serializer.forEachVersion(versions::add);
        Assert.assertEquals(IntLists.mutable.with(expectedVersion), versions);
    }

    @Test
    public void testPlatformVsExtraRepos()
    {
        String platform = "platform";
        MutableList<CodeRepository> repos = runtime.getCodeStorage().getAllRepositories().select(r -> platform.equals(r.getName()), Lists.mutable.ofInitialCapacity(1));
        Assert.assertEquals(1, repos.size());

        CompositeCodeStorage codeStorage = new CompositeCodeStorage(new ClassLoaderCodeStorage(getCodeRepositories()));
        PureRuntime platformRuntime = new PureRuntimeBuilder(codeStorage)
                .withRuntimeStatus(getPureRuntimeStatus())
                .withFactoryRegistryOverride(getFactoryRegistryOverride())
                .setTransactionalByDefault(isTransactionalByDefault())
                .withOptions(getOptions())
                .build();
        platformRuntime.loadAndCompileCore();
        platformRuntime.loadAndCompileSystem();

        ReferenceIdProviders platformReferenceIdProviders = ReferenceIdProviders.builder()
                .withAvailableExtensions()
                .withProcessorSupport(platformRuntime.getProcessorSupport())
                .build();
        ConcreteElementSerializer platformSerializer = ConcreteElementSerializer.builder(platformRuntime.getProcessorSupport())
                .withExtension(this.extension)
                .withReferenceIdProviders(platformReferenceIdProviders)
                .build();
        ConcreteElementDeserializer platformDeserializer = ConcreteElementDeserializer.builder()
                .withExtension(this.extension)
                .build();

        GraphTools.getTopLevelAndPackagedElements(platformRuntime.getProcessorSupport())
                .select(c -> c.getSourceInformation() != null)
                .forEach(platformElement ->
                {
                    String path = PackageableElement.getUserPathForPackageableElement(platformElement);
                    CoreInstance fullElement = runtime.getCoreInstance(path);

                    byte[] fullSerialized = serialize(path, fullElement, this.serializer);
                    byte[] platformSerialized = serialize(path, platformElement, platformSerializer);
                    Assert.assertArrayEquals(path, fullSerialized, platformSerialized);

                    SerializableConcreteElement fullDeserialized = deserialize(path, fullSerialized, this.deserializer);
                    SerializableConcreteElement platformDeserialized = deserialize(path, platformSerialized, platformDeserializer);
                    if (!platformDeserialized.equals(fullDeserialized))
                    {
                        Assert.assertEquals(path, platformDeserialized.getPath(), fullDeserialized.getPath());
                        Assert.assertEquals(path, platformDeserialized.getReferenceIdVersion(), fullDeserialized.getReferenceIdVersion());
                        Assert.assertEquals(path, platformDeserialized.getInstanceData().size(), fullDeserialized.getInstanceData().size());
                        if (!platformDeserialized.getInstanceData().equals(fullDeserialized.getInstanceData()))
                        {
                            platformDeserialized.getInstanceData().forEachWithIndex((platformInstanceData, i) ->
                            {
                                InstanceData fullInstanceData = fullDeserialized.getInstanceData(i);
                                Assert.assertEquals(path + ".instanceData[" + i + "]", platformInstanceData, fullInstanceData);
                            });
                        }
                        Assert.assertEquals(path, platformDeserialized, fullDeserialized);
                    }
                });
    }

    @Test
    public void testSerializeDeserializeAll()
    {
        GraphTools.getTopLevelAndPackagedElements(processorSupport)
                .select(c -> c.getSourceInformation() != null)
                .forEach(this::testSerializeDeserialize);
    }

    @Test
    public void testUnpairedSurrogate()
    {
        String sourceId = "/ref_test/unpaired_surrogate.pure";
        compileTestSource(sourceId, "function test::unpairedSurrogate():String[1]\n{\n  'a\\uD802b'\n}\n");
        try
        {
            CoreInstance function = runtime.getFunction("test::unpairedSurrogate():String[1]");
            PureCompilationException e = Assert.assertThrows(PureCompilationException.class, () -> this.serializer.serialize(new ByteArrayOutputStream(), function));
            Assert.assertEquals("Unpaired surrogate in a value of property 'values' at test::unpairedSurrogate__String_1_.expressionSequence: 'a\\uD802b'", e.getInfo());
            Assert.assertEquals(sourceId, e.getSourceInformation().getSourceId());
            Assert.assertEquals(3, e.getSourceInformation().getLine());
        }
        finally
        {
            runtime.delete(sourceId);
            runtime.compile();
        }
    }

    @Test
    public void testDecimals()
    {
        String sourceId = "/ref_test/decimals.pure";
        compileTestSource(sourceId, "function test::decimals():Decimal[*]\n{\n  [1e3d, 1.0e3d, 1.5e3d, 0e5d, 1000d, 7.50d, 1e-3d, 1e2147483648d]\n}\n");
        try
        {
            CoreInstance function = runtime.getFunction("test::decimals():Decimal[*]");
            SerializableConcreteElement deserialized = serializeAndDeserialize("test::decimals__Decimal_MANY_", function, this.serializer, this.deserializer);
            MutableList<BigDecimal> decimals = Lists.mutable.empty();
            deserialized.getInstanceData().forEach(data -> data.getPropertyValues().forEach(pv -> pv.getValues().forEach(new ValueOrReferenceConsumer()
            {
                @Override
                protected void accept(Value.DecimalValue value)
                {
                    decimals.add(value.getValue());
                }
            })));

            // these are the same Decimals as the compiler made, not only the same numbers
            Assert.assertEquals(
                    Lists.mutable.with("1e3", "10e2", "15e2", "0e5", "1000", "7.50", "0.001").collect(BigDecimal::new).with(BigDecimal.ONE.scaleByPowerOfTen(Integer.MAX_VALUE).scaleByPowerOfTen(1)),
                    decimals);
            testSerializeDeserialize(function);
        }
        finally
        {
            runtime.delete(sourceId);
            runtime.compile();
        }
    }

    @Test
    public void testBackReferencePropertySourceType()
    {
        // b applies a, so the applications of a hold an internal back reference. The source type of applications,
        // Function, is also that of name and functionName: remove them, so that no other property brings that string.
        String sourceId = "/ref_test/back_reference_source_type.pure";
        compileTestSource(sourceId, "Class test::BackReferenceSourceType\n{\n  a() {1}: Integer[1];\n  b() {$this.a()}: Integer[1];\n}\n");
        try
        {
            String path = "test::BackReferenceSourceType";
            CoreInstance element = runtime.getCoreInstance(path);
            element.getValueForMetaPropertyToMany(M3Properties.qualifiedProperties).forEach(qp ->
            {
                qp.removeProperty(M3Properties.name);
                qp.removeProperty(M3Properties.functionName);
            });

            SerializableConcreteElement deserialized = serializeAndDeserialize(path, element, this.serializer, this.deserializer);
            Assert.assertTrue(deserialized.getInstanceData().anySatisfy(data -> data.getPropertyValues().anySatisfy(pv ->
                    M3Properties.applications.equals(pv.getPropertyName()) && M3Paths.Function.equals(pv.getPropertySourceType()))));

            // the test shows something only if applications is the one place that the element writes Function
            MutableList<String> otherUses = Lists.mutable.empty();
            deserialized.getInstanceData().forEachWithIndex((data, id) ->
            {
                if (M3Paths.Function.equals(data.getClassifierPath()) || M3Paths.Function.equals(data.getReferenceId()))
                {
                    otherUses.add("instance " + id);
                }
                data.getPropertyValues().forEach(pv ->
                {
                    String where = "instance " + id + "." + pv.getPropertyName();
                    if (!M3Properties.applications.equals(pv.getPropertyName()) && M3Paths.Function.equals(pv.getPropertySourceType()))
                    {
                        otherUses.add(where + " (source type)");
                    }
                    pv.getValues().forEach(new ValueOrReferenceConsumer()
                    {
                        @Override
                        protected void accept(Reference.ExternalReference reference)
                        {
                            if (M3Paths.Function.equals(reference.getId()))
                            {
                                otherUses.add(where + " (reference)");
                            }
                        }

                        @Override
                        protected void accept(Value.StringValue value)
                        {
                            if (M3Paths.Function.equals(value.getValue()))
                            {
                                otherUses.add(where + " (value)");
                            }
                        }
                    });
                });
            });
            Assert.assertEquals(Lists.fixedSize.empty(), otherUses);

            testSerializeDeserialize(element);
        }
        finally
        {
            runtime.delete(sourceId);
            runtime.compile();
        }
    }

    @Test
    public void testSourceIdOfReferenceUsage()
    {
        // The type of next is the class, so the class has reference usages whose owners, generic types of next, belong to
        // the element. Each reference usage then belongs to the element too, whatever its own source information.
        String sourceId = "/ref_test/source_id_of_reference_usage.pure";
        compileTestSource(sourceId, "Class test::SourceIdOfReferenceUsage\n{\n  next: test::SourceIdOfReferenceUsage[0..1];\n}\n");
        try
        {
            String path = "test::SourceIdOfReferenceUsage";
            CoreInstance element = runtime.getCoreInstance(path);
            CoreInstance refUsage = element.getValueForMetaPropertyToMany(M3Properties.referenceUsages).getFirst();
            Assert.assertNotNull(refUsage);

            // in the element's source, the reference usage keeps its source information
            refUsage.setSourceInformation(new SourceInformation(sourceId, 3, 9, 3, 9, 3, 38));
            testSerializeDeserialize(element);

            // in another source, it cannot: readers would give it the element's source id
            SourceInformation otherSourceInfo = new SourceInformation("/ref_test/other.pure", 3, 9, 3, 9, 3, 38);
            refUsage.setSourceInformation(otherSourceInfo);
            SerializableConcreteElement generated = SerializableConcreteElementGenerator.generate(element, this.referenceIdProviders.provider(), processorSupport);
            int index = generated.getInstanceData().detectIndex(data -> otherSourceInfo.equals(data.getSourceInformation()));
            Assert.assertNotEquals(-1, index);
            IllegalArgumentException e = Assert.assertThrows(IllegalArgumentException.class, () -> this.serializer.serialize(new ByteArrayOutputStream(), element));
            Assert.assertEquals("Cannot serialize test::SourceIdOfReferenceUsage: source id other than the element's, '" + sourceId + "', in the source information of instance " + index + " (meta::pure::metamodel::ReferenceUsage): " + otherSourceInfo.getMessage(), e.getMessage());
        }
        finally
        {
            runtime.delete(sourceId);
            runtime.compile();
        }
    }

    @Test
    public void testSerializeSerializableForm()
    {
        SerializableConcreteElement element = newSerializable(
                InstanceData.newInstanceData("A", "a::C", new SourceInformation("/a.pure", 1, 1, 1, 7, 300, 1), "a::A", 3, Lists.immutable.with(
                        PropertyValues.newPropertyValues("others", "a::C", Reference.newInternalReference(1), Reference.newExternalReference("a::B")),
                        PropertyValues.newPropertyValues("values", "a::C",
                                Value.newBooleanValue(true),
                                Value.newByteValue((byte) -1),
                                Value.newDateValue(DateFunctions.newPureDate(2026)),
                                Value.newDateTimeValue(DateFunctions.newPureDate(2026, 12, 23, 9, 5, 3, "0120")),
                                Value.newStrictDateValue(DateFunctions.newPureDate(2026, 12, 23)),
                                Value.newLatestDateValue(),
                                Value.newDecimalValue(new BigDecimal("1E+3")),
                                Value.newDecimalValue(new BigDecimal("-7.50")),
                                Value.newFloatValue(new BigDecimal("-0.25")),
                                Value.newIntegerValue(Integer.MIN_VALUE),
                                Value.newIntegerValue(Integer.MAX_VALUE + 1L),
                                Value.newIntegerValue(BigInteger.valueOf(Long.MIN_VALUE).subtract(BigInteger.ONE)),
                                Value.newStrictTimeValue(StrictTimeFunctions.newPureStrictTime(8, 4)),
                                Value.newStringValue("caf\u00E9 \uD802\uDC00"),
                                Value.newStringValue("")))),
                InstanceData.newInstanceData(null, "a::D", null, null, 0, Lists.immutable.empty()));

        byte[] bytes = serialize(element.getPath(), element);
        SerializableConcreteElement deserialized = deserialize(element.getPath(), bytes, this.deserializer);
        Assert.assertEquals(element, deserialized);
        Assert.assertArrayEquals(bytes, serialize(element.getPath(), deserialized));

        ByteArrayOutputStream withVersion = new ByteArrayOutputStream();
        this.serializer.serialize(withVersion, element, this.extension.version());
        Assert.assertArrayEquals(bytes, withVersion.toByteArray());

        // the reference id version is the form's, whatever versions the serializer has
        SerializableConcreteElement otherVersion = SerializableConcreteElement.newSerializableConcreteElement(element.getPath(), -7, element.getInstanceData());
        Assert.assertEquals(otherVersion, deserialize(element.getPath(), serialize(element.getPath(), otherVersion), this.deserializer));
    }

    @Test
    public void testSerializeUnrepresentableForms()
    {
        SourceInformation sourceInfo = new SourceInformation("/a.pure", 1, 1, 1, 1, 9, 1);
        assertUnserializable("the element has no source information",
                InstanceData.newInstanceData("A", "a::C", null, "a::A", 0, Lists.immutable.empty()));
        assertUnserializable("source id other than the element's, '/a.pure', in the source information of instance 1 (a::D): /b.pure:2cc3-4",
                InstanceData.newInstanceData("A", "a::C", sourceInfo, "a::A", 0, Lists.immutable.empty()),
                InstanceData.newInstanceData(null, "a::D", new SourceInformation("/b.pure", 2, 3, 2, 4), null, 0, Lists.immutable.empty()));
        assertUnserializable("unknown compile state in the compile states of instance 0 (a::C): 0x41",
                InstanceData.newInstanceData("A", "a::C", sourceInfo, "a::A", 0x41, Lists.immutable.empty()));
        assertUnserializable("unpaired surrogate in the name of instance 0 (a::C): 'A\\uD802'",
                InstanceData.newInstanceData("A\uD802", "a::C", sourceInfo, "a::A", 0, Lists.immutable.empty()));

        assertUnserializable("invalid internal id in a value of property 'p' of instance 0 (a::C): 1", Reference.newInternalReference(1));
        assertUnserializable("invalid internal id in a value of property 'p' of instance 0 (a::C): -1", Reference.newInternalReference(-1));
        assertUnserializable("unpaired surrogate in a value of property 'p' of instance 0 (a::C): '\\uDC00'", Value.newStringValue("\uDC00"));
        assertUnserializable("unpaired surrogate in a value of property 'p' of instance 0 (a::C): 'a::\\uDC00'", Reference.newExternalReference("a::\uDC00"));
    }

    @Test
    public void testSerializeNonCanonicalNumbers()
    {
        for (String string : new String[]{"1", "1.00", "0.50", "1E+1", "0"})
        {
            BigDecimal value = new BigDecimal(string);
            assertUnserializable("non-canonical Float in a value of property 'p' of instance 0 (a::C): " + value, Value.newFloatValue(value));
        }
        assertUnserializable("non-canonical Integer in a value of property 'p' of instance 0 (a::C): 5 in a Long", Value.newIntegerValue(5L));
        assertUnserializable("non-canonical Integer in a value of property 'p' of instance 0 (a::C): -2147483648 in a Long", Value.newIntegerValue((long) Integer.MIN_VALUE));
        assertUnserializable("non-canonical Integer in a value of property 'p' of instance 0 (a::C): 5 in a BigInteger", Value.newIntegerValue(BigInteger.valueOf(5)));
        assertUnserializable("non-canonical Integer in a value of property 'p' of instance 0 (a::C): 9223372036854775807 in a BigInteger", Value.newIntegerValue(BigInteger.valueOf(Long.MAX_VALUE)));
    }

    @Test
    @SuppressWarnings("deprecation")
    public void testSerializeElementWithExtension()
    {
        CoreInstance element = runtime.getCoreInstance(M3Paths.Class);
        StringIndexer stringIndexer = StringIndexer.defaultStringIndexer();

        ByteArrayOutputStream expected = new ByteArrayOutputStream();
        this.extension.serialize(expected, SerializableConcreteElementGenerator.generate(element, this.referenceIdProviders.provider(), processorSupport), stringIndexer);

        ByteArrayOutputStream actual = new ByteArrayOutputStream();
        this.extension.serialize(actual, element, stringIndexer, this.referenceIdProviders.provider(), processorSupport);
        Assert.assertArrayEquals(expected.toByteArray(), actual.toByteArray());
    }

    private void assertUnserializable(String expectedProblem, ValueOrReference value)
    {
        assertUnserializable(expectedProblem, InstanceData.newInstanceData("A", "a::C", new SourceInformation("/a.pure", 1, 1, 1, 1, 9, 1), "a::A", 0, Lists.immutable.with(PropertyValues.newPropertyValues("p", "a::C", value))));
    }

    private void assertUnserializable(String expectedProblem, InstanceData... instances)
    {
        SerializableConcreteElement element = newSerializable(instances);
        IllegalArgumentException e = Assert.assertThrows(expectedProblem, IllegalArgumentException.class, () -> this.serializer.serialize(new ByteArrayOutputStream(), element));
        Assert.assertEquals("Cannot serialize a::A: " + expectedProblem, e.getMessage());
    }

    private SerializableConcreteElement newSerializable(InstanceData... instances)
    {
        return SerializableConcreteElement.newSerializableConcreteElement("a::A", this.referenceIdProviders.getDefaultVersion(), Lists.immutable.with(instances));
    }

    private void testSerializeDeserialize(CoreInstance element)
    {
        String path = PackageableElement.getUserPathForPackageableElement(element);
        byte[] bytes = serialize(path, element, this.serializer);
        SerializableConcreteElement deserialized = deserialize(path, bytes, this.deserializer);
        Assert.assertEquals(path, SerializableConcreteElementGenerator.generate(element, this.referenceIdProviders.provider(), processorSupport), deserialized);
        Assert.assertArrayEquals(path, bytes, serialize(path, deserialized));
        Assert.assertEquals(path, deserialized.getPath());
        Assert.assertEquals(path, this.referenceIdProviders.getDefaultVersion(), deserialized.getReferenceIdVersion());
        IntObjectMap<CoreInstance> intRefs = buildInternalIdMap(deserialized, element);
        MutableObjectIntMap<CoreInstance> reverseIntRefs = ObjectIntMaps.mutable.ofInitialCapacity(intRefs.size());
        intRefs.forEachKeyValue((internalId, refElement) -> reverseIntRefs.put(refElement, internalId));
        assertDeserialization(deserialized, intRefs, reverseIntRefs);
    }

    private SerializableConcreteElement serializeAndDeserialize(String path, CoreInstance element, ConcreteElementSerializer serializer, ConcreteElementDeserializer deserializer)
    {
        byte[] bytes = serialize(path, element, serializer);
        return deserialize(path, bytes, deserializer);
    }

    private byte[] serialize(String path, CoreInstance element, ConcreteElementSerializer serializer)
    {
        try
        {
            ByteArrayOutputStream stream = new ByteArrayOutputStream();
            serializer.serialize(stream, element);
            return stream.toByteArray();
        }
        catch (Exception e)
        {
            throw new RuntimeException("Error serializing " + path, e);
        }
    }

    private byte[] serialize(String path, SerializableConcreteElement element)
    {
        try
        {
            ByteArrayOutputStream stream = new ByteArrayOutputStream();
            this.serializer.serialize(stream, element);
            return stream.toByteArray();
        }
        catch (Exception e)
        {
            throw new RuntimeException("Error serializing " + path, e);
        }
    }

    private SerializableConcreteElement deserialize(String path, byte[] bytes, ConcreteElementDeserializer deserializer)
    {
        try
        {
            return deserializer.deserialize(new ByteArrayInputStream(bytes));
        }
        catch (Exception e)
        {
            throw new RuntimeException("Error deserializing " + path, e);
        }
    }

    private IntObjectMap<CoreInstance> buildInternalIdMap(SerializableConcreteElement concreteElement, CoreInstance element)
    {
        MutableIntObjectMap<CoreInstance> intRefs = IntObjectMaps.mutable.empty();
        intRefs.put(0, element);
        buildInternalIdMapFromOrdinaryProps(concreteElement, intRefs, concreteElement.getPath(), element, concreteElement.getConcreteElementData());
        buildInternalIdMapFromBackRefs(intRefs, concreteElement);
        Assert.assertEquals(concreteElement.getPath(), intRefs.keysView().toSortedList(), IntInterval.zeroTo(concreteElement.getInstanceData().size() - 1));
        return intRefs;
    }

    private void buildInternalIdMapFromOrdinaryProps(SerializableConcreteElement concreteElement, MutableIntObjectMap<CoreInstance> intRefs, String path, CoreInstance element, InstanceData instanceData)
    {
        MutableMap<String, PropertyValues> deserializedPropertyValues = Maps.mutable.empty();
        instanceData.getPropertyValues().forEach(pv ->
        {
            if ((deserializedPropertyValues.put(pv.getPropertyName(), pv) != null))
            {
                Assert.fail("Multiple property values for '" + pv.getPropertyName() + "' for " + path);
            }
        });

        processorSupport.class_getSimpleProperties(processorSupport.getClassifier(element)).forEach(property ->
        {
            String key = property.getName();
            ListIterable<? extends CoreInstance> values = element.getValueForMetaPropertyToMany(key);
            if (values.notEmpty() && !isBackRefProperty(property))
            {
                ListIterable<ValueOrReference> pValues = deserializedPropertyValues.get(key).getValues();
                String keyPath = path + "." + key;
                Assert.assertEquals(keyPath, values.size(), pValues.size());
                values.forEachWithIndex((value, i) ->
                {
                    String keyPathWithIndex = keyPath + "[" + i + "]";
                    pValues.get(i).visit(new ValueOrReferenceConsumer()
                    {
                        @Override
                        protected void accept(Reference.InternalReference reference)
                        {
                            int internalId = reference.getId();
                            CoreInstance found = intRefs.get(internalId);
                            if (found == null)
                            {
                                intRefs.put(internalId, value);
                                buildInternalIdMapFromOrdinaryProps(concreteElement, intRefs, keyPathWithIndex, value, concreteElement.getInstanceData(internalId));
                            }
                        }
                    });
                });
            }
        });
    }

    private void buildInternalIdMapFromBackRefs(MutableIntObjectMap<CoreInstance> intRefs, SerializableConcreteElement concreteElement)
    {
        MutableObjectIntMap<CoreInstance> reverseIntRefs = ObjectIntMaps.mutable.ofInitialCapacity(intRefs.size());
        intRefs.forEachKeyValue((internalId, instance) -> reverseIntRefs.put(instance, internalId));
        concreteElement.getInstanceData().forEachWithIndex((instanceData, id) ->
        {
            CoreInstance instance = intRefs.get(id);
            MutableList<? extends CoreInstance> values = instance.getValueForMetaPropertyToMany(M3Properties.referenceUsages)
                    .select(v -> reverseIntRefs.containsKey(getBackRefOwner(M3Properties.referenceUsages, v)), Lists.mutable.empty());
            if (values.notEmpty())
            {
                ListIterable<ValueOrReference> pValues = instanceData.getPropertyValues().detect(pv -> M3Properties.referenceUsages.equals(pv.getPropertyName())).getValues();
                Assert.assertEquals(instanceData.getReferenceId(), values.size(), pValues.size());
                values.sortThisByInt(v -> reverseIntRefs.get(getBackRefOwner(M3Properties.referenceUsages, v)));
                values.forEach(ru -> intRefs.put(intRefs.size(), ru));
            }
        });
    }

    private void assertDeserialization(SerializableConcreteElement concreteElement, IntObjectMap<CoreInstance> intRefs, ObjectIntMap<CoreInstance> reverseIntRefs)
    {
        ReferenceIdResolver referenceIdResolver = this.referenceIdResolvers.resolver(concreteElement.getReferenceIdVersion());
        concreteElement.getInstanceData().forEachWithIndex((instanceData, intId) ->
        {
            String path = (instanceData.getReferenceId() == null) ? (concreteElement.getPath() + "#" + intId) : instanceData.getReferenceId();
            CoreInstance element = intRefs.get(intId);
            if (ModelRepository.isAnonymousInstanceName(element.getName()))
            {
                Assert.assertNull(path, instanceData.getName());
            }
            else
            {
                Assert.assertEquals(path, element.getName(), instanceData.getName());
            }
            Assert.assertEquals(path, element.getSourceInformation(), instanceData.getSourceInformation());
            Assert.assertEquals(path, PackageableElement.getUserPathForPackageableElement(processorSupport.getClassifier(element)), instanceData.getClassifierPath());

            MutableMap<String, PropertyValues> deserializedPropertyValues = Maps.mutable.empty();
            instanceData.getPropertyValues().forEach(pv ->
            {
                if ((deserializedPropertyValues.put(pv.getPropertyName(), pv) != null))
                {
                    Assert.fail("Multiple property values for '" + pv.getPropertyName() + "' for " + path);
                }
            });

            MutableList<String> nonEmptyPropertyKeys = Lists.mutable.empty();
            processorSupport.class_getSimpleProperties(processorSupport.getClassifier(element)).forEach(property ->
            {
                String key = property.getName();
                ListIterable<? extends CoreInstance> values = element.getValueForMetaPropertyToMany(key);
                if (values.notEmpty())
                {
                    boolean isBackRef = isBackRefProperty(property);
                    if (!isBackRef || values.anySatisfy(v -> reverseIntRefs.containsKey(getBackRefOwner(key, v))))
                    {
                        nonEmptyPropertyKeys.add(key);
                        PropertyValues pValues = deserializedPropertyValues.get(key);
                        if (pValues != null)
                        {
                            Assert.assertEquals(path + "." + key, PackageableElement.getUserPathForPackageableElement(Property.getPropertySourceType(property, processorSupport)), pValues.getPropertySourceType());
                        }
                    }
                }
            });
            Assert.assertEquals(path, nonEmptyPropertyKeys.toSortedList(), deserializedPropertyValues.keysView().toSortedList());

            nonEmptyPropertyKeys.forEach(key ->
            {
                ListIterable<? extends CoreInstance> values = element.getValueForMetaPropertyToMany(key);
                if (isBackRefProperty(key))
                {
                    values = values.select(v -> reverseIntRefs.containsKey(getBackRefOwner(key, v)), Lists.mutable.empty())
                            .sortThisBy(v -> reverseIntRefs.get(getBackRefOwner(key, v)));
                }
                ListIterable<ValueOrReference> pValues = deserializedPropertyValues.get(key).getValues();
                String keyPath = path + "." + key;
                Assert.assertEquals(keyPath, values.size(), pValues.size());
                values.forEachWithIndex((value, i) ->
                {
                    String keyPathWithIndex = keyPath + "[" + i + "]";
                    pValues.get(i).visit(new ValueOrReferenceConsumer()
                    {
                        @Override
                        protected void accept(Reference.ExternalReference reference)
                        {
                            CoreInstance resolved = referenceIdResolver.resolveReference(reference.getId());
                            Assert.assertSame(keyPathWithIndex + "=" + reference.getId(), value, resolved);
                        }

                        @Override
                        protected void accept(Reference.InternalReference reference)
                        {
                            int internalId = reference.getId();
                            CoreInstance found = intRefs.get(internalId);
                            Assert.assertSame(keyPathWithIndex + "=" + internalId, value, found);
                        }

                        @Override
                        protected void accept(Value.BooleanValue bValue)
                        {
                            assertValue(keyPathWithIndex, value, PrimitiveUtilities::getBooleanValue, bValue);
                        }

                        @Override
                        protected void accept(Value.ByteValue bValue)
                        {
                            assertValue(keyPathWithIndex, value, PrimitiveUtilities::getByteValue, bValue);
                        }

                        @Override
                        protected void accept(Value.DateValue dValue)
                        {
                            assertValue(keyPathWithIndex, value, PrimitiveUtilities::getDateValue, dValue);
                        }

                        @Override
                        protected void accept(Value.DateTimeValue dtValue)
                        {
                            assertValue(keyPathWithIndex, value, PrimitiveUtilities::getDateValue, dtValue);
                        }

                        @Override
                        protected void accept(Value.StrictDateValue sdValue)
                        {
                            assertValue(keyPathWithIndex, value, PrimitiveUtilities::getDateValue, sdValue);
                        }

                        @Override
                        protected void accept(Value.LatestDateValue ldValue)
                        {
                            assertValue(keyPathWithIndex, value, v -> null, ldValue);
                        }

                        @Override
                        protected void accept(Value.DecimalValue dValue)
                        {
                            assertValue(keyPathWithIndex, value, PrimitiveUtilities::getDecimalValue, dValue);
                        }

                        @Override
                        protected void accept(Value.FloatValue fValue)
                        {
                            assertValue(keyPathWithIndex, value, PrimitiveUtilities::getFloatValue, fValue);
                        }

                        @Override
                        protected void accept(Value.IntegerValue iValue)
                        {
                            assertValue(keyPathWithIndex, value, PrimitiveUtilities::getIntegerValue, iValue);
                        }

                        @Override
                        protected void accept(Value.StrictTimeValue stValue)
                        {
                            assertValue(keyPathWithIndex, value, PrimitiveUtilities::getStrictTimeValue, stValue);
                        }

                        @Override
                        protected void accept(Value.StringValue sValue)
                        {
                            assertValue(keyPathWithIndex, value, PrimitiveUtilities::getStringValue, sValue);
                        }
                    });
                });
            });
        });
    }

    private void assertValue(String message, CoreInstance expectedInstance, Function<CoreInstance, ?> valueExtractor, Value<?> actualValue)
    {
        Assert.assertEquals(message, PackageableElement.getUserPathForPackageableElement(processorSupport.getClassifier(expectedInstance)), actualValue.getClassifierPath());
        Assert.assertEquals(message, valueExtractor.apply(expectedInstance), actualValue.getValue());
    }

    private boolean isBackRefProperty(String propertyName)
    {
        return this.backRefProperties.containsKey(propertyName);
    }

    private boolean isBackRefProperty(CoreInstance property)
    {
        ImmutableList<String> backRefPropertyPath = this.backRefProperties.get(property.getName());
        return (backRefPropertyPath != null) && backRefPropertyPath.equals(Property.calculatePropertyPath(property, processorSupport));
    }

    private CoreInstance getBackRefOwner(String propertyName, CoreInstance value)
    {
        return M3Properties.referenceUsages.equals(propertyName) ? value.getValueForMetaPropertyToOne(M3Properties.owner) : value;
    }

    protected abstract ConcreteElementSerializerExtension getExtension();
}
