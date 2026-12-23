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
import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.api.list.MutableList;
import org.finos.legend.pure.m3.navigation.M3Paths;
import org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementSerializer;
import org.finos.legend.pure.m3.serialization.compiler.element.SerializableConcreteElement;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleBackReferenceIndex;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleManifest;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataGenerator;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataSerializer;
import org.finos.legend.pure.m3.serialization.filesystem.usercodestorage.classpath.ClassLoaderCodeStorage;
import org.finos.legend.pure.m3.serialization.filesystem.usercodestorage.composite.CompositeCodeStorage;
import org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiled;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.ClassRule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.BufferedOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;
import java.util.jar.JarOutputStream;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;

public class TestPeltFileComparer extends AbstractPureTestWithCoreCompiled
{
    private static final String ANY_FILE = "meta/pure/metamodel/type/Any.pelt";
    private static final String CLASS_FILE = "meta/pure/metamodel/type/Class.pelt";
    private static final String PACKAGE_FILE = "Package.pelt";
    private static final String MANIFEST_FILE = "org/finos/legend/pure/module/platform.pmf";

    @ClassRule
    public static TemporaryFolder TMP = new TemporaryFolder();

    private static FileSerializer fileSerializer;
    private static PeltFileComparer comparer;
    private static ModuleMetadata platform;

    @BeforeClass
    public static void setUpRuntime()
    {
        setUpRuntime(getFunctionExecution(), new CompositeCodeStorage(new ClassLoaderCodeStorage(getCodeRepositories())), getExtra());
        ConcreteElementSerializer elementSerializer = ConcreteElementSerializer.builder(processorSupport).withLoadedExtensions().build();
        ModuleMetadataSerializer moduleSerializer = ModuleMetadataSerializer.builder().withLoadedExtensions().build();
        fileSerializer = FileSerializer.builder()
                .withFilePathProvider(FilePathProvider.builder().withLoadedExtensions().build())
                .withSerializers(elementSerializer, moduleSerializer)
                .build();
        comparer = new PeltFileComparer(PeltFileReader.builder().withSerializers(elementSerializer.getDeserializer(), moduleSerializer).build());
        platform = ModuleMetadataGenerator.fromPureRuntime(runtime).generateModuleMetadata("platform");
    }

    @Test
    public void testSameFiles() throws IOException
    {
        Path first = newBuild(2, 3);
        Path second = newBuild(2, 3);
        Path jar = newJar(first);

        // every file that FileSerializer wrote is compared
        int fileCount = getFiles(first).size();
        Assert.assertEquals(11, fileCount);
        assertComparison(fileCount, Lists.fixedSize.empty(), first, second);
        assertComparison(fileCount, Lists.fixedSize.empty(), first, jar);
        assertComparison(fileCount, Lists.fixedSize.empty(), jar, second);
        assertComparison(fileCount, Lists.fixedSize.empty(), jar, jar);
    }

    @Test
    public void testFileSystemRoot() throws IOException
    {
        // the root directory of a file system has no file name
        Path directory = newBuild(2, 3);
        try (FileSystem fileSystem = FileSystems.newFileSystem(newJar(directory), (ClassLoader) null))
        {
            Path root = fileSystem.getPath("/");
            Assert.assertNull(root.getFileName());
            assertComparison(11, Lists.fixedSize.empty(), root, directory);
            assertComparison(11, Lists.fixedSize.empty(), directory, root);
        }
    }

    @Test
    public void testDifferentEncoding() throws IOException
    {
        Path first = newBuild(1, 2);
        Path second = newBuild(2, 3);
        MutableList<PeltFileDifference> differences = Lists.mutable.empty();
        int count = comparer.compare(first, second, differences::add);
        Assert.assertEquals(getFiles(first).size(), count);

        // every file has the same content, but the versions compress it or not
        Assert.assertEquals(getFiles(first), differences.collect(PeltFileDifference::getPath));
        differences.forEach(difference ->
        {
            Assert.assertSame(difference.toString(), PeltFileDifference.Kind.DIFFERENT_ENCODING, difference.getKind());
            Assert.assertEquals(difference.getPath(), difference.getFirst().getContent(), difference.getSecond().getContent());
            Assert.assertEquals(difference.getPath(), difference.getFirst().getVersion() + 1, difference.getSecond().getVersion());
            Assert.assertNull(difference.getFirstError());
            Assert.assertNull(difference.getSecondError());
        });
        ListIterable<String> strings = differences.collect(PeltFileDifference::toString);
        Assert.assertTrue(strings.contains(ANY_FILE + ": same content, different encoding (first version 1, second version 2)"));
        Assert.assertTrue(strings.contains(MANIFEST_FILE + ": same content, different encoding (first version 2, second version 3)"));
    }

    @Test
    public void testMissingFiles() throws IOException
    {
        Path first = newBuild(2, 3);
        Path second = newBuild(2, 3);
        int fileCount = getFiles(first).size();
        Files.delete(first.resolve(CLASS_FILE));
        Files.delete(second.resolve(ANY_FILE));
        Files.delete(second.resolve(MANIFEST_FILE));
        ListIterable<String> expected = Lists.fixedSize.with(
                ANY_FILE + ": only in first",
                CLASS_FILE + ": only in second",
                MANIFEST_FILE + ": only in first");
        assertComparison(fileCount, expected, first, second);
        assertComparison(fileCount, expected, newJar(first), newJar(second));
    }

    @Test
    public void testDifferentContent() throws IOException
    {
        Path first = newBuild(2, 3);
        Path second = newBuild(2, 3);
        int fileCount = getFiles(first).size();

        // put another element's file in the place of Any's, and change the manifest
        Files.copy(second.resolve(CLASS_FILE), second.resolve(ANY_FILE), StandardCopyOption.REPLACE_EXISTING);
        ModuleManifest manifest = ModuleManifest.builder(platform.getManifest()).withDependency("other").build();
        fileSerializer.serializeModuleManifest(second, manifest);

        MutableList<PeltFileDifference> differences = Lists.mutable.empty();
        Assert.assertEquals(fileCount, comparer.compare(first, second, differences::add));
        Assert.assertEquals(
                Lists.fixedSize.with(
                        ANY_FILE + ": different content (both version 2)",
                        MANIFEST_FILE + ": different content (both version 3)"),
                differences.collect(PeltFileDifference::toString));
        Assert.assertEquals(M3Paths.Any, ((SerializableConcreteElement) differences.get(0).getFirst().getContent()).getPath());
        Assert.assertEquals(M3Paths.Class, ((SerializableConcreteElement) differences.get(0).getSecond().getContent()).getPath());
        Assert.assertEquals(platform.getManifest(), differences.get(1).getFirst().getContent());
        Assert.assertEquals(manifest, differences.get(1).getSecond().getContent());
    }

    @Test
    public void testUnreadableFiles() throws IOException
    {
        Path first = newBuild(2, 3);
        Path second = newBuild(2, 3);
        int fileCount = getFiles(first).size();

        // unreadable in the first, in the second, and in both; the last is the same on both sides, so it is no difference
        Files.write(first.resolve(ANY_FILE), new byte[]{1, 2, 3});
        Files.write(second.resolve(CLASS_FILE), Arrays.copyOf(Files.readAllBytes(second.resolve(CLASS_FILE)), 40));
        Files.write(first.resolve(MANIFEST_FILE), new byte[16]);
        Files.write(second.resolve(MANIFEST_FILE), new byte[0]);
        Files.write(first.resolve(PACKAGE_FILE), new byte[]{4, 5, 6});
        Files.write(second.resolve(PACKAGE_FILE), new byte[]{4, 5, 6});

        MutableList<PeltFileDifference> differences = Lists.mutable.empty();
        Assert.assertEquals(fileCount, comparer.compare(first, second, differences::add));
        Assert.assertEquals(Lists.fixedSize.with(ANY_FILE, CLASS_FILE, MANIFEST_FILE), differences.collect(PeltFileDifference::getPath));
        differences.forEach(difference -> Assert.assertSame(difference.toString(), PeltFileDifference.Kind.UNREADABLE, difference.getKind()));

        PeltFileDifference any = differences.get(0);
        Assert.assertNull(any.getFirst());
        Assert.assertEquals(M3Paths.Any, ((SerializableConcreteElement) any.getSecond().getContent()).getPath());
        Assert.assertNull(any.getSecondError());
        Assert.assertEquals(ANY_FILE + ": unreadable (first: java.lang.IllegalArgumentException: Not a PELT file: too short to have a header (length 3))", any.toString());

        PeltFileDifference cls = differences.get(1);
        Assert.assertEquals(M3Paths.Class, ((SerializableConcreteElement) cls.getFirst().getContent()).getPath());
        Assert.assertNull(cls.getSecond());
        Assert.assertNull(cls.getFirstError());
        Assert.assertEquals(CLASS_FILE + ": unreadable (second: " + cls.getSecondError() + ")", cls.toString());

        PeltFileDifference manifest = differences.get(2);
        Assert.assertNull(manifest.getFirst());
        Assert.assertNull(manifest.getSecond());
        Assert.assertEquals(MANIFEST_FILE + ": unreadable (first: java.lang.IllegalArgumentException: Not a PELT file: unknown signature 0x0000000000000000; " +
                "second: java.lang.IllegalArgumentException: Not a PELT file: too short to have a header (length 0))", manifest.toString());
    }

    @Test
    public void testOtherFiles() throws IOException
    {
        Path first = TMP.newFolder().toPath();
        Path second = TMP.newFolder().toPath();
        assertComparison(0, Lists.fixedSize.empty(), first, second);

        // files that are not PELT files are ignored, and so is a directory with a name like one
        Files.write(first.resolve("a.txt"), "a".getBytes(StandardCharsets.UTF_8));
        Files.write(second.resolve("a.txt"), "b".getBytes(StandardCharsets.UTF_8));
        Files.write(first.resolve("pelt"), "c".getBytes(StandardCharsets.UTF_8));
        Files.createDirectory(second.resolve("d.pelt"));
        assertComparison(0, Lists.fixedSize.empty(), first, second);
    }

    @Test
    public void testNoSuchDirectoryOrJar() throws IOException
    {
        Path directory = TMP.newFolder().toPath();
        Path missing = directory.resolve("missing.jar");
        UncheckedIOException e1 = Assert.assertThrows(UncheckedIOException.class, () -> comparer.compare(directory, missing, d -> Assert.fail(d.toString())));
        Assert.assertTrue(e1.getMessage(), e1.getMessage().startsWith("Error comparing " + directory + " and " + missing + ": "));
        Assert.assertTrue(e1.getCause().toString(), (e1.getCause() instanceof NoSuchFileException) || (e1.getCause() instanceof FileNotFoundException));

        Path notJar = Files.write(directory.resolve("not.jar"), "not a jar".getBytes(StandardCharsets.UTF_8));
        UncheckedIOException e2 = Assert.assertThrows(UncheckedIOException.class, () -> comparer.compare(notJar, directory, d -> Assert.fail(d.toString())));
        Assert.assertTrue(e2.getCause().toString(), e2.getCause() instanceof ZipException);
    }

    private static Path newBuild(int elementVersion, int metadataVersion) throws IOException
    {
        Path directory = TMP.newFolder().toPath();
        for (String path : new String[]{M3Paths.Any, M3Paths.Class, M3Paths.Package})
        {
            fileSerializer.serializeElement(directory, runtime.getCoreInstance(path), 1, elementVersion, 1);
        }
        fileSerializer.serializeModuleManifest(directory, platform.getManifest(), 1, metadataVersion);
        fileSerializer.serializeModuleSourceMetadata(directory, platform.getSourceMetadata(), 1, metadataVersion);
        fileSerializer.serializeModuleExternalReferenceMetadata(directory, platform.getExternalReferenceMetadata(), 1, metadataVersion);
        // the platform has thousands of element back reference files: a few are enough
        platform.getBackReferenceMetadata().getBackReferences().take(3).forEach(ebr -> fileSerializer.serializeModuleElementBackReferenceMetadata(directory, platform.getName(), ebr, 1, metadataVersion));
        fileSerializer.serializeModuleBackReferenceIndex(directory, ModuleBackReferenceIndex.fromBackReferenceMetadata(platform.getBackReferenceMetadata()), 1, metadataVersion);
        fileSerializer.serializeModuleFunctionNameMetadata(directory, platform.getFunctionNameMetadata(), 1, metadataVersion);
        return directory;
    }

    private static Path newJar(Path directory) throws IOException
    {
        Path jar = TMP.newFolder().toPath().resolve("test.jar");
        try (JarOutputStream stream = new JarOutputStream(new BufferedOutputStream(Files.newOutputStream(jar))))
        {
            for (String file : getFiles(directory))
            {
                stream.putNextEntry(new ZipEntry(file));
                stream.write(Files.readAllBytes(directory.resolve(file)));
                stream.closeEntry();
            }
        }
        return jar;
    }

    private static List<String> getFiles(Path directory) throws IOException
    {
        try (Stream<Path> stream = Files.walk(directory))
        {
            return stream.filter(Files::isRegularFile)
                    .map(file -> directory.relativize(file).toString().replace(directory.getFileSystem().getSeparator(), "/"))
                    .sorted()
                    .collect(Collectors.toList());
        }
    }

    private static void assertComparison(int expectedCount, ListIterable<String> expectedDifferences, Path first, Path second)
    {
        MutableList<String> differences = Lists.mutable.empty();
        int count = comparer.compare(first, second, difference -> differences.add(difference.toString()));
        Assert.assertEquals(expectedDifferences, differences);
        Assert.assertEquals(expectedCount, count);
    }
}
