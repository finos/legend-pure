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

package org.finos.legend.pure.m3.serialization.compiler.element.v2;

import org.eclipse.collections.api.list.ListIterable;
import org.finos.legend.pure.m3.navigation.PackageableElement.PackageableElement;
import org.finos.legend.pure.m3.serialization.compiler.CanonicalDeflater;
import org.finos.legend.pure.m3.serialization.compiler.element.AbstractTestConcreteElementSerializerExtension;
import org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementSerializerExtension;
import org.finos.legend.pure.m3.serialization.compiler.element.SerializableConcreteElement;
import org.finos.legend.pure.m3.serialization.compiler.element.SerializableConcreteElementGenerator;
import org.finos.legend.pure.m3.serialization.compiler.element.v1.ConcreteElementSerializerV1;
import org.finos.legend.pure.m3.serialization.compiler.reference.ReferenceIdProvider;
import org.finos.legend.pure.m3.serialization.compiler.reference.ReferenceIdProviders;
import org.finos.legend.pure.m3.serialization.compiler.strings.StringIndexer;
import org.finos.legend.pure.m3.tools.GraphTools;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayOutputStream;

public class TestConcreteElementSerializerV2 extends AbstractTestConcreteElementSerializerExtension
{
    @Override
    protected ConcreteElementSerializerExtension getExtension()
    {
        return new ConcreteElementSerializerV2();
    }

    @Test
    public void testPayloadIsDeflatedV1Payload()
    {
        // The V2 payload is the V1 payload as raw deflate from the canonical encoder, so that it depends on the V1
        // payload alone, wherever it is written
        ConcreteElementSerializerV1 v1 = new ConcreteElementSerializerV1();
        ConcreteElementSerializerV2 v2 = new ConcreteElementSerializerV2();
        StringIndexer stringIndexer = StringIndexer.defaultStringIndexer();
        ReferenceIdProvider referenceIdProvider = ReferenceIdProviders.builder()
                .withAvailableExtensions()
                .withProcessorSupport(processorSupport)
                .build()
                .provider();

        ListIterable<? extends CoreInstance> elements = GraphTools.getTopLevelAndPackagedElements(processorSupport)
                .select(e -> e.getSourceInformation() != null)
                .toList();
        Assert.assertNotEquals(0, elements.size());

        for (CoreInstance element : elements)
        {
            String path = PackageableElement.getUserPathForPackageableElement(element);
            SerializableConcreteElement serializable = SerializableConcreteElementGenerator.generate(element, referenceIdProvider, processorSupport);

            ByteArrayOutputStream v1Stream = new ByteArrayOutputStream();
            v1.serialize(v1Stream, serializable, stringIndexer);

            ByteArrayOutputStream v2Stream = new ByteArrayOutputStream();
            v2.serialize(v2Stream, serializable, stringIndexer);

            Assert.assertArrayEquals(path, CanonicalDeflater.deflate(v1Stream.toByteArray()), v2Stream.toByteArray());
        }
    }
}
