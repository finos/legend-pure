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
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.factory.Sets;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.map.MutableMap;
import org.eclipse.collections.api.set.MutableSet;
import org.finos.legend.pure.m3.navigation.PackageableElement.PackageableElement;
import org.finos.legend.pure.m3.navigation.ProcessorSupport;
import org.finos.legend.pure.m3.serialization.compiler.PeltFileType;
import org.finos.legend.pure.m3.serialization.compiler.PureCompilerSerializer;
import org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementSerializer;
import org.finos.legend.pure.m3.serialization.compiler.element.SerializableConcreteElement;
import org.finos.legend.pure.m3.serialization.compiler.element.SerializableConcreteElementGenerator;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ElementBackReferenceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleBackReferenceIndex;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleExternalReferenceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleFunctionNameMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleManifest;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataGenerator;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataSerializer;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleSourceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.reference.ReferenceIdProvider;
import org.finos.legend.pure.m3.serialization.compiler.reference.ReferenceIdProviders;
import org.finos.legend.pure.m3.serialization.runtime.PureRuntime;
import org.finos.legend.pure.m3.tools.GraphTools;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.junit.Assert;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Checks of the PELT files of all modules in a runtime, written with the default versions.
 */
public class PeltFileChecker
{
    private final ProcessorSupport processorSupport;
    private final ModuleMetadataGenerator moduleMetadataGenerator;
    private final ReferenceIdProvider referenceIdProvider;
    private final FilePathProvider filePathProvider;
    private final ConcreteElementSerializer elementSerializer;
    private final ModuleMetadataSerializer moduleSerializer;
    private final PeltFileReader reader;

    private PeltFileChecker(PureRuntime runtime)
    {
        this.processorSupport = runtime.getProcessorSupport();
        this.moduleMetadataGenerator = ModuleMetadataGenerator.fromPureRuntime(runtime);
        ReferenceIdProviders referenceIdProviders = ReferenceIdProviders.builder().withAvailableExtensions().withProcessorSupport(this.processorSupport).build();
        this.referenceIdProvider = referenceIdProviders.provider(this.moduleMetadataGenerator.getReferenceIdVersion());
        this.filePathProvider = FilePathProvider.builder().withLoadedExtensions().build();
        this.elementSerializer = ConcreteElementSerializer.builder(this.processorSupport).withLoadedExtensions().withReferenceIdProviders(referenceIdProviders).build();
        this.moduleSerializer = ModuleMetadataSerializer.builder().withLoadedExtensions().build();
        this.reader = PeltFileReader.builder().withSerializers(this.elementSerializer.getDeserializer(), this.moduleSerializer).build();
    }

    /**
     * Check the files of a runtime against what they decode to and against the compiled graph:
     * <ul>
     *   <li>Decoding each file, and encoding the result again with the version that wrote the file, gives the same
     *       bytes. So each file is a function of its content alone, with nothing after the end of it.</li>
     *   <li>Each element file holds the serializable form that is generated from the graph.</li>
     *   <li>The element back reference files, from all modules together, hold the back references that are generated
     *       from the graph.</li>
     * </ul>
     *
     * @param runtime         runtime with compiled sources
     * @param expectedModules names of modules whose files must be among those checked
     */
    public static void checkRoundTrips(PureRuntime runtime, String... expectedModules)
    {
        new PeltFileChecker(runtime).checkRoundTrips(expectedModules);
    }

    /**
     * Check that two runtimes, which have compiled the same sources, have the same files. A difference means that the
     * compiler, or a serializer, depends on something other than the sources, such as the order of a collection that
     * hashes instances by identity.
     *
     * @param runtime1 runtime with compiled sources
     * @param runtime2 another runtime, with the same sources compiled separately
     */
    public static void checkSameFiles(PureRuntime runtime1, PureRuntime runtime2)
    {
        MutableMap<String, byte[]> files1 = new PeltFileChecker(runtime1).serializeAll();
        MutableMap<String, byte[]> files2 = new PeltFileChecker(runtime2).serializeAll();
        Assert.assertTrue(files1.notEmpty());
        Assert.assertEquals(files1.keySet(), files2.keySet());
        Assert.assertEquals(Lists.fixedSize.empty(), files1.keysView().reject(name -> Arrays.equals(files1.get(name), files2.get(name))).toSortedList());
    }

    private void checkRoundTrips(String... expectedModules)
    {
        MutableMap<String, PeltFile> files = Maps.mutable.empty();
        serializeAll().forEachKeyValue((name, bytes) ->
        {
            PeltFile file = this.reader.read(bytes);
            Assert.assertArrayEquals(name, bytes, encode(file));
            files.put(name, file);
        });
        for (String module : expectedModules)
        {
            Assert.assertTrue(module, files.containsKey(this.filePathProvider.getModuleManifestResourceName(module)));
        }
        Assert.assertEquals(Sets.mutable.with(PeltFileType.values()), files.collect(PeltFile::getType).toSet());

        MutableMap<String, CoreInstance> elements = Maps.mutable.empty();
        GraphTools.getTopLevelAndPackagedElements(this.processorSupport)
                .select(e -> e.getSourceInformation() != null)
                .forEach(e -> elements.put(PackageableElement.getUserPathForPackageableElement(e), e));
        checkElements(files, elements);
        checkBackReferences(files, elements);
    }

    private void checkElements(MutableMap<String, PeltFile> files, MutableMap<String, CoreInstance> elements)
    {
        Assert.assertEquals(elements.size(), files.count(f -> f.getType() == PeltFileType.ELEMENT));
        elements.forEachKeyValue((path, element) ->
        {
            PeltFile file = files.get(this.filePathProvider.getElementResourceName(path));
            Assert.assertNotNull(path, file);
            Assert.assertEquals(path, SerializableConcreteElementGenerator.generate(element, this.referenceIdProvider, this.processorSupport), file.getContent());
        });
    }

    private void checkBackReferences(MutableMap<String, PeltFile> files, MutableMap<String, CoreInstance> elements)
    {
        MutableMap<String, ElementBackReferenceMetadata.Builder> fromFiles = Maps.mutable.empty();
        files.forEachValue(file ->
        {
            if (file.getType() == PeltFileType.ELEMENT_BACK_REFERENCE_METADATA)
            {
                ElementBackReferenceMetadata metadata = (ElementBackReferenceMetadata) file.getContent();
                Assert.assertEquals(metadata.getElementPath(), this.referenceIdProvider.version(), metadata.getReferenceIdVersion());
                fromFiles.getIfAbsentPut(metadata.getElementPath(), this::newBackReferenceBuilder).addMetadata(metadata);
            }
        });
        MutableList<String> unidentified = Lists.mutable.empty();
        MutableSet<String> withBackReferences = Sets.mutable.empty();
        elements.forEachKeyValue((path, element) ->
        {
            ElementBackReferenceMetadata generated = SerializableConcreteElementGenerator.generateBackReferences(element, this.referenceIdProvider, this.processorSupport,
                    (instance, propertyName, value) -> unidentified.add(path + ": " + instance + "." + propertyName + "=" + value));
            ElementBackReferenceMetadata expected = fromFiles.getIfAbsentPut(path, this::newBackReferenceBuilder).withElementPath(path).build();
            Assert.assertEquals(path, expected, generated);
            if (generated.getInstanceBackReferenceMetadata().notEmpty())
            {
                withBackReferences.add(path);
            }
        });
        Assert.assertEquals(Lists.fixedSize.empty(), unidentified);
        Assert.assertTrue(withBackReferences.notEmpty());
        // only virtual packages have back references but no element file
        fromFiles.keysView().reject(elements::containsKey).forEach(path ->
        {
            CoreInstance pkg = this.processorSupport.package_getByUserPath(path);
            Assert.assertNotNull(path, pkg);
            Assert.assertNull(path, pkg.getSourceInformation());
        });
    }

    private ElementBackReferenceMetadata.Builder newBackReferenceBuilder()
    {
        return ElementBackReferenceMetadata.builder().withReferenceIdVersion(this.referenceIdProvider.version());
    }

    private MutableMap<String, byte[]> serializeAll()
    {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zipStream = new ZipOutputStream(bytes))
        {
            PureCompilerSerializer.builder()
                    .withFileSerializer(FileSerializer.builder().withFilePathProvider(this.filePathProvider).withSerializers(this.elementSerializer, this.moduleSerializer).build())
                    .withModuleMetadataGenerator(this.moduleMetadataGenerator)
                    .withProcessorSupport(this.processorSupport)
                    .build()
                    .serializeAll(zipStream);
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }

        MutableMap<String, byte[]> files = Maps.mutable.empty();
        try (ZipInputStream zipStream = new ZipInputStream(new ByteArrayInputStream(bytes.toByteArray())))
        {
            for (ZipEntry entry = zipStream.getNextEntry(); entry != null; entry = zipStream.getNextEntry())
            {
                if (!entry.isDirectory())
                {
                    Assert.assertNull(entry.getName(), files.put(entry.getName(), readBytes(zipStream)));
                }
            }
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
        return files;
    }

    private byte[] encode(PeltFile file)
    {
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        int version = file.getVersion();
        switch (file.getType())
        {
            case ELEMENT:
            {
                this.elementSerializer.serialize(stream, (SerializableConcreteElement) file.getContent(), version);
                break;
            }
            case MODULE_MANIFEST:
            {
                this.moduleSerializer.serializeManifest(stream, (ModuleManifest) file.getContent(), version);
                break;
            }
            case MODULE_SOURCE_METADATA:
            {
                this.moduleSerializer.serializeSourceMetadata(stream, (ModuleSourceMetadata) file.getContent(), version);
                break;
            }
            case MODULE_EXTERNAL_REFERENCE_METADATA:
            {
                this.moduleSerializer.serializeExternalReferenceMetadata(stream, (ModuleExternalReferenceMetadata) file.getContent(), version);
                break;
            }
            case ELEMENT_BACK_REFERENCE_METADATA:
            {
                this.moduleSerializer.serializeBackReferenceMetadata(stream, (ElementBackReferenceMetadata) file.getContent(), version);
                break;
            }
            case MODULE_BACK_REFERENCE_INDEX:
            {
                this.moduleSerializer.serializeBackReferenceIndex(stream, (ModuleBackReferenceIndex) file.getContent(), version);
                break;
            }
            case MODULE_FUNCTION_NAME_METADATA:
            {
                this.moduleSerializer.serializeFunctionNameMetadata(stream, (ModuleFunctionNameMetadata) file.getContent(), version);
                break;
            }
            default:
            {
                throw new IllegalStateException("Unhandled PELT file type: " + file.getType());
            }
        }
        return stream.toByteArray();
    }

    private static byte[] readBytes(InputStream stream) throws IOException
    {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = stream.read(buffer)) != -1)
        {
            bytes.write(buffer, 0, read);
        }
        return bytes.toByteArray();
    }
}
