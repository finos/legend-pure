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
import org.finos.legend.pure.m3.navigation.M3Paths;
import org.finos.legend.pure.m3.navigation.M3Properties;
import org.finos.legend.pure.m3.serialization.compiler.reference.AbstractReferenceTest;
import org.finos.legend.pure.m3.serialization.compiler.reference.ReferenceIdProvider;
import org.finos.legend.pure.m3.serialization.compiler.reference.ReferenceIdProviders;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.finos.legend.pure.m4.exception.PureCompilationException;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

// The tests of the serializer extensions also check the forms that this generates, for every element of the platform
public class TestSerializableConcreteElementGenerator extends AbstractReferenceTest
{
    private static final String SOURCE_ID = "/ref_test/generator.pure";

    @After
    public void deleteSource()
    {
        runtime.delete(SOURCE_ID);
        runtime.compile();
    }

    @Test
    public void testElementAndItsInstances()
    {
        compileTestSource(SOURCE_ID, "Class test::GeneratorA\n{\n  name: String[1];\n  next: test::GeneratorA[0..1];\n}\n");
        CoreInstance element = runtime.getCoreInstance("test::GeneratorA");
        ReferenceIdProvider referenceIdProvider = newReferenceIdProvider();
        SerializableConcreteElement form = SerializableConcreteElementGenerator.generate(element, referenceIdProvider, processorSupport);

        Assert.assertEquals("test::GeneratorA", form.getPath());
        Assert.assertEquals(referenceIdProvider.version(), form.getReferenceIdVersion());

        InstanceData data = form.getConcreteElementData();
        Assert.assertEquals("GeneratorA", data.getName());
        Assert.assertEquals(M3Paths.Class, data.getClassifierPath());
        Assert.assertEquals("test::GeneratorA", data.getReferenceId());
        Assert.assertEquals(element.getSourceInformation(), data.getSourceInformation());
        Assert.assertEquals(element.getCompileStates().toBitSet(), data.getCompileStateBitSet());

        // properties are sorted by name, and only those with values are present
        ListIterable<String> propertyNames = data.getPropertyValues().collect(PropertyValues::getPropertyName);
        Assert.assertEquals(propertyNames.toSortedList(), propertyNames);
        data.getPropertyValues().forEach(pv -> Assert.assertTrue(pv.getPropertyName(), pv.getValues().notEmpty()));

        Assert.assertEquals(Lists.fixedSize.with(Value.newStringValue("GeneratorA")), getValues(data, M3Properties.name));
        Assert.assertEquals(Lists.fixedSize.with(Reference.newExternalReference("test")), getValues(data, M3Properties._package));

        // instances that belong to the element are held in the form, and referred to by index
        ListIterable<InstanceData> properties = getValues(data, M3Properties.properties).collect(v -> form.getInstanceData(((Reference.InternalReference) v).getId()));
        Assert.assertEquals(Lists.fixedSize.with("name", "next"), properties.collect(InstanceData::getName));

        // the class is the type of next, so it has a reference usage whose owner is the generic type of next
        ListIterable<InstanceData> refUsages = getValues(data, M3Properties.referenceUsages).collect(v -> form.getInstanceData(((Reference.InternalReference) v).getId()));
        Assert.assertFalse(refUsages.isEmpty());
        refUsages.forEach(refUsage ->
        {
            Assert.assertEquals(M3Paths.ReferenceUsage, refUsage.getClassifierPath());
            Assert.assertEquals(Reference.InternalReference.class, getValues(refUsage, M3Properties.owner).getOnly().getClass());
        });
    }

    @Test
    public void testBackReferencesFromOtherElements()
    {
        String source = "Class test::GeneratorA\n{\n}\n";
        compileTestSource(SOURCE_ID, source);
        SerializableConcreteElement alone = SerializableConcreteElementGenerator.generate(runtime.getCoreInstance("test::GeneratorA"), newReferenceIdProvider(), processorSupport);

        runtime.modify(SOURCE_ID, source + "\nClass test::GeneratorB extends test::GeneratorA\n{\n  a: test::GeneratorA[1];\n}\n");
        runtime.compile();
        CoreInstance element = runtime.getCoreInstance("test::GeneratorA");
        Assert.assertTrue(element.getValueForMetaPropertyToMany(M3Properties.specializations).notEmpty());
        Assert.assertTrue(element.getValueForMetaPropertyToMany(M3Properties.referenceUsages).notEmpty());
        Assert.assertEquals(alone, SerializableConcreteElementGenerator.generate(element, newReferenceIdProvider(), processorSupport));
    }

    @Test
    public void testUnresolvedStub()
    {
        compileTestSource(SOURCE_ID, "Class test::GeneratorA\n{\n  next: test::GeneratorA[0..1];\n}\n");
        CoreInstance element = runtime.getCoreInstance("test::GeneratorA");
        ReferenceIdProvider referenceIdProvider = newReferenceIdProvider();
        CoreInstance stub = element.getValueForMetaPropertyToMany(M3Properties.properties).getOnly()
                .getValueForMetaPropertyToOne(M3Properties.genericType)
                .getValueForMetaPropertyToOne(M3Properties.rawType);
        Assert.assertEquals("ImportStub", processorSupport.getClassifier(stub).getName());
        stub.removeProperty(M3Properties.resolvedNode);

        PureCompilationException e = Assert.assertThrows(PureCompilationException.class, () -> SerializableConcreteElementGenerator.generate(element, referenceIdProvider, processorSupport));
        Assert.assertEquals("Unresolved ImportStub at test::GeneratorA.properties.genericType.rawType: 'test::GeneratorA'", e.getInfo());
        Assert.assertEquals(stub.getSourceInformation(), e.getSourceInformation());
    }

    @Test
    public void testNoSourceInformation()
    {
        compileTestSource(SOURCE_ID, "Class test::GeneratorA\n{\n}\n");
        CoreInstance pkg = runtime.getCoreInstance("test");
        Assert.assertNull(pkg.getSourceInformation());
        IllegalArgumentException e = Assert.assertThrows(IllegalArgumentException.class, () -> SerializableConcreteElementGenerator.generate(pkg, newReferenceIdProvider(), processorSupport));
        Assert.assertEquals("Missing source information for test", e.getMessage());
    }

    private ReferenceIdProvider newReferenceIdProvider()
    {
        // a provider keeps the ids that it computes, so each compiled graph needs a new one
        return ReferenceIdProviders.builder().withAvailableExtensions().withProcessorSupport(processorSupport).build().provider();
    }

    private ListIterable<ValueOrReference> getValues(InstanceData data, String propertyName)
    {
        PropertyValues propertyValues = data.getPropertyValues().detect(pv -> propertyName.equals(pv.getPropertyName()));
        Assert.assertNotNull(propertyName, propertyValues);
        return propertyValues.getValues();
    }
}
