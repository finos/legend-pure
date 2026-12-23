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

import org.eclipse.collections.api.list.ListIterable;
import org.finos.legend.pure.m3.navigation.M3Paths;
import org.finos.legend.pure.m3.navigation.PackageableElement.PackageableElement;
import org.finos.legend.pure.m3.serialization.compiler.PeltFileType;
import org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementDeserializer;
import org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementSerializer;
import org.finos.legend.pure.m3.serialization.compiler.element.SerializableConcreteElement;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ElementBackReferenceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleBackReferenceIndex;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataGenerator;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataSerializer;
import org.finos.legend.pure.m3.serialization.filesystem.usercodestorage.classpath.ClassLoaderCodeStorage;
import org.finos.legend.pure.m3.serialization.filesystem.usercodestorage.composite.CompositeCodeStorage;
import org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiled;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.function.Consumer;

public class TestPeltFileReader extends AbstractPureTestWithCoreCompiled
{
    private static ConcreteElementSerializer elementSerializer;
    private static ConcreteElementDeserializer elementDeserializer;
    private static ModuleMetadataSerializer moduleSerializer;
    private static PeltFileReader reader;

    @BeforeClass
    public static void setUpRuntime()
    {
        setUpRuntime(getFunctionExecution(), new CompositeCodeStorage(new ClassLoaderCodeStorage(getCodeRepositories())), getExtra());
        elementSerializer = ConcreteElementSerializer.builder(processorSupport).withLoadedExtensions().build();
        elementDeserializer = ConcreteElementDeserializer.builder().withLoadedExtensions().build();
        moduleSerializer = ModuleMetadataSerializer.builder().withLoadedExtensions().build();
        reader = PeltFileReader.builder().withSerializers(elementDeserializer, moduleSerializer).build();
    }

    @Test
    public void testSignatures()
    {
        // signatures are part of the file format, so they may not change
        Object[][] expected = {
                {PeltFileType.ELEMENT, 0x014FD4C4B66395B9L},
                {PeltFileType.MODULE_MANIFEST, 0x2F39EC3629C726ADL},
                {PeltFileType.MODULE_SOURCE_METADATA, 0x000954221B6C8DEEL},
                {PeltFileType.MODULE_EXTERNAL_REFERENCE_METADATA, 0x014FD4C4E32742D8L},
                {PeltFileType.ELEMENT_BACK_REFERENCE_METADATA, 0x2F39EB6D4ED125D8L},
                {PeltFileType.MODULE_BACK_REFERENCE_INDEX, 0x014FD4C3472D71A9L},
                {PeltFileType.MODULE_FUNCTION_NAME_METADATA, 0x2F39EBC0940C7D86L}
        };
        Assert.assertEquals(PeltFileType.values().length, expected.length);
        for (Object[] pair : expected)
        {
            Assert.assertEquals(pair[0].toString(), pair[1], ((PeltFileType) pair[0]).getSignature());
            Assert.assertSame(pair[0], PeltFileType.fromSignature((Long) pair[1]));
        }
        Assert.assertNull(PeltFileType.fromSignature(0L));
    }

    @Test
    public void testElements()
    {
        for (String path : new String[]{M3Paths.Package, M3Paths.Class, M3Paths.Any, M3Paths.AggregationKind, "meta::pure::functions::lang::if_Boolean_1__Function_1__Function_1__T_m_"})
        {
            CoreInstance element = runtime.getCoreInstance(path);
            Assert.assertNotNull(path, element);
            elementSerializer.forEachVersion(version ->
            {
                byte[] bytes = write(stream -> elementSerializer.serialize(stream, element, version, elementSerializer.getReferenceIdProviders().provider().version()));
                SerializableConcreteElement expected = elementDeserializer.deserialize(new ByteArrayInputStream(bytes));
                Assert.assertEquals(PackageableElement.getUserPathForPackageableElement(element), expected.getPath());
                assertFile(PeltFileType.ELEMENT, version, expected, bytes);
            });
        }
    }

    @Test
    public void testModuleMetadata()
    {
        ModuleMetadata platform = ModuleMetadataGenerator.fromPureRuntime(runtime).generateModuleMetadata("platform");
        ListIterable<ElementBackReferenceMetadata> backReferences = platform.getBackReferenceMetadata().getBackReferences();
        Assert.assertTrue(backReferences.notEmpty());
        ModuleBackReferenceIndex index = ModuleBackReferenceIndex.fromBackReferenceMetadata(platform.getBackReferenceMetadata());
        moduleSerializer.forEachVersion(version ->
        {
            assertFile(PeltFileType.MODULE_MANIFEST, version, platform.getManifest(), write(stream -> moduleSerializer.serializeManifest(stream, platform.getManifest(), version)));
            assertFile(PeltFileType.MODULE_SOURCE_METADATA, version, platform.getSourceMetadata(), write(stream -> moduleSerializer.serializeSourceMetadata(stream, platform.getSourceMetadata(), version)));
            assertFile(PeltFileType.MODULE_EXTERNAL_REFERENCE_METADATA, version, platform.getExternalReferenceMetadata(), write(stream -> moduleSerializer.serializeExternalReferenceMetadata(stream, platform.getExternalReferenceMetadata(), version)));
            assertFile(PeltFileType.ELEMENT_BACK_REFERENCE_METADATA, version, backReferences.getFirst(), write(stream -> moduleSerializer.serializeBackReferenceMetadata(stream, backReferences.getFirst(), version)));
            assertFile(PeltFileType.MODULE_BACK_REFERENCE_INDEX, version, index, write(stream -> moduleSerializer.serializeBackReferenceIndex(stream, index, version)));
            assertFile(PeltFileType.MODULE_FUNCTION_NAME_METADATA, version, platform.getFunctionNameMetadata(), write(stream -> moduleSerializer.serializeFunctionNameMetadata(stream, platform.getFunctionNameMetadata(), version)));
        });
    }

    @Test
    public void testNotPeltFiles()
    {
        assertInvalid("Not a PELT file: too short to have a header (length 0)", new byte[0]);
        assertInvalid("Not a PELT file: too short to have a header (length 11)", ByteBuffer.allocate(11).putLong(PeltFileType.ELEMENT.getSignature()).array());
        assertInvalid("Not a PELT file: unknown signature 0x00000000CAFEBABE", ByteBuffer.allocate(16).putLong(0xCAFEBABEL).array());
    }

    @Test
    public void testUnknownVersions()
    {
        for (PeltFileType type : PeltFileType.values())
        {
            assertInvalid("Unknown extension: -1", ByteBuffer.allocate(16).putLong(type.getSignature()).putInt(-1).array());
        }
    }

    @Test
    public void testSerializersRequired()
    {
        NullPointerException e1 = Assert.assertThrows(NullPointerException.class, () -> PeltFileReader.builder().withModuleMetadataSerializer(moduleSerializer).build());
        Assert.assertEquals("concrete element deserializer is required", e1.getMessage());

        NullPointerException e2 = Assert.assertThrows(NullPointerException.class, () -> PeltFileReader.builder().withConcreteElementDeserializer(elementDeserializer).build());
        Assert.assertEquals("module serializer is required", e2.getMessage());
    }

    private static byte[] write(Consumer<ByteArrayOutputStream> writer)
    {
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        writer.accept(stream);
        return stream.toByteArray();
    }

    private static void assertFile(PeltFileType expectedType, int expectedVersion, Object expectedContent, byte[] bytes)
    {
        String message = expectedType + " version " + expectedVersion;
        PeltFile file = reader.read(bytes);
        Assert.assertSame(message, expectedType, file.getType());
        Assert.assertEquals(message, expectedVersion, file.getVersion());
        Assert.assertEquals(message, expectedContent, file.getContent());
    }

    private static void assertInvalid(String expectedMessage, byte[] bytes)
    {
        IllegalArgumentException e = Assert.assertThrows(IllegalArgumentException.class, () -> reader.read(bytes));
        Assert.assertEquals(expectedMessage, e.getMessage());
    }
}
