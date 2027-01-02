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

package org.finos.legend.pure.m3.serialization.compiler.file;

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Sets;
import org.eclipse.collections.api.factory.SortedMaps;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.map.sorted.MutableSortedMap;
import org.finos.legend.pure.m3.navigation.M3ProcessorSupport;
import org.finos.legend.pure.m3.navigation.ProcessorSupport;
import org.finos.legend.pure.m3.serialization.compiler.PeltFileType;
import org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementSerializer;
import org.finos.legend.pure.m3.serialization.compiler.element.SerializableConcreteElement;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataSerializer;
import org.finos.legend.pure.m3.serialization.compiler.strings.StringIndexer;
import org.finos.legend.pure.m4.ModelRepository;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.ClassRule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.zip.ZipException;

/**
 * Tests {@link PeltFileCanonicalityChecker} on the files of the PELT corpus, which are canonical, and on changed copies of
 * them, which are not.
 */
public class TestPeltFileCanonicalityChecker
{
    private static final String VALUES_FILE = "corpus/forms/Values.pelt";

    @ClassRule
    public static TemporaryFolder TMP = new TemporaryFolder();

    private static ProcessorSupport processorSupport;
    private static PeltFileReader reader;
    private static PeltFileCanonicalityChecker checker;
    private static MutableList<PeltCorpusCase> corpus;

    @BeforeClass
    public static void setUp() throws IOException, URISyntaxException
    {
        // Nothing here needs a compiled graph
        processorSupport = new M3ProcessorSupport(new ModelRepository());
        ConcreteElementSerializer elementSerializer = ConcreteElementSerializer.builder(processorSupport).withLoadedExtensions().build();
        ModuleMetadataSerializer moduleSerializer = ModuleMetadataSerializer.builder().withLoadedExtensions().build();
        reader = PeltFileReader.builder().withSerializers(elementSerializer.getDeserializer(), moduleSerializer).build();
        checker = new PeltFileCanonicalityChecker(elementSerializer, moduleSerializer);
        corpus = PeltCorpusCase.findCases(Paths.get(Objects.requireNonNull(TestPeltFileCanonicalityChecker.class.getResource("/pelt-corpus")).toURI()));
    }

    @Test
    public void testCanonicalFiles() throws IOException
    {
        Assert.assertTrue(corpus.notEmpty());
        for (PeltCorpusCase corpusCase : corpus)
        {
            for (PeltCorpusCase.FileSet fileSet : corpusCase.getFileSets())
            {
                assertNonCanonical(fileSet.read().size(), Lists.mutable.empty(), fileSet.getZip());
            }
        }
        for (PeltCorpusCase.FileSet fileSet : getFormsFileSets())
        {
            MutableSortedMap<String, byte[]> files = fileSet.read();
            assertNonCanonical(files.size(), Lists.mutable.empty(), writeDirectory(files));
        }
    }

    @Test
    public void testTrailingBytes() throws IOException
    {
        testAllFiles((file, bytes) -> append(bytes, new byte[]{0}), file -> true, NonCanonicalPeltFile.Kind.TRAILING_BYTES, "bytes after the end of the content");
    }

    @Test
    public void testDifferentCompression() throws IOException
    {
        testAllFiles(TestPeltFileCanonicalityChecker::compressDifferently, TestPeltFileCanonicalityChecker::isCompressed, NonCanonicalPeltFile.Kind.DIFFERENT_COMPRESSION, "different compression");
    }

    @Test
    public void testDifferentCompressionAndTrailingBytes() throws IOException
    {
        // Differences in compression are to be expected in files of earlier releases, so they must not hide anything else
        testAllFiles((file, bytes) -> append(compressDifferently(file, bytes), new byte[]{1, 2, 3}), file -> true, NonCanonicalPeltFile.Kind.TRAILING_BYTES, "bytes after the end of the content");
    }

    @Test
    public void testDifferentEncoding() throws IOException
    {
        // The same content, with an earlier version of the string index
        StringIndexer stringIndexer = StringIndexer.builder().withLoadedExtensions().withDefaultVersion(2).build();
        PeltFileEncoder encoder = new PeltFileEncoder(
                ConcreteElementSerializer.builder(processorSupport).withLoadedExtensions().withStringIndexer(stringIndexer).build(),
                ModuleMetadataSerializer.builder().withLoadedExtensions().withStringIndexer(stringIndexer).build());
        testAllFiles((file, bytes) -> encoder.encode(file.getContent(), file.getVersion()), file -> true, NonCanonicalPeltFile.Kind.DIFFERENT_ENCODING, "different encoding");
    }

    @Test
    public void testUnwritableContent() throws IOException
    {
        // Put 1, with leading zeros, in the place of 9223372036854775808: a number in the form for those that do not fit in
        // 64 bits, though it does. Releases before 5.115.0 wrote such literals this way. The form has the number of digits
        // and then a byte for each pair of them.
        byte[] large = {0, 19, 92, 23, 37, 20, 36, 85, 47, 75, 80, 8};
        byte[] small = {0, 19, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1};
        PeltCorpusCase.FileSet fileSet = getFormsFileSets().detect(set -> set.getZip().endsWith("files-element1-metadata2.zip"));
        MutableSortedMap<String, byte[]> files = fileSet.read();
        byte[] bytes = files.get(VALUES_FILE);
        int index = indexOf(bytes, large);
        Assert.assertNotEquals(-1, index);
        System.arraycopy(small, 0, bytes, index, small.length);

        MutableList<NonCanonicalPeltFile> nonCanonical = Lists.mutable.empty();
        Assert.assertEquals(files.size(), checker.check(writeZip(files), nonCanonical::add));
        Assert.assertEquals(Lists.mutable.with(VALUES_FILE), nonCanonical.collect(NonCanonicalPeltFile::getPath));
        NonCanonicalPeltFile file = nonCanonical.get(0);
        Assert.assertSame(NonCanonicalPeltFile.Kind.UNWRITABLE, file.getKind());
        Assert.assertEquals("corpus::forms::Values", ((SerializableConcreteElement) file.getFile().getContent()).getPath());
        Assert.assertEquals("Cannot serialize corpus::forms::Values: non-canonical Integer in a value of property 'integers' of instance 0 (corpus::forms::Thing): 1 in a BigInteger", file.getError().getMessage());
        Assert.assertEquals(VALUES_FILE + ": content cannot be written (version 1; " + file.getError() + ")", file.toString());
    }

    @Test
    public void testUnreadableFiles() throws IOException
    {
        MutableSortedMap<String, byte[]> files = SortedMaps.mutable.empty();
        files.put("a/canonical.pelt", getFormsFileSets().getLast().read().get(VALUES_FILE));
        files.put("a/empty.pelt", new byte[0]);
        files.put("b/truncated.pelt", Arrays.copyOf(files.get("a/canonical.pelt"), 40));
        files.put("b/unknown.pmf", new byte[16]);

        MutableList<NonCanonicalPeltFile> nonCanonical = Lists.mutable.empty();
        Assert.assertEquals(4, checker.check(writeDirectory(files), nonCanonical::add));
        Assert.assertEquals(Lists.mutable.with("a/empty.pelt", "b/truncated.pelt", "b/unknown.pmf"), nonCanonical.collect(NonCanonicalPeltFile::getPath));
        nonCanonical.forEach(file ->
        {
            Assert.assertSame(file.toString(), NonCanonicalPeltFile.Kind.UNREADABLE, file.getKind());
            Assert.assertNull(file.toString(), file.getFile());
            Assert.assertNotNull(file.toString(), file.getError());
        });
        Assert.assertEquals("a/empty.pelt: unreadable (java.lang.IllegalArgumentException: Not a PELT file: too short to have a header (length 0))", nonCanonical.get(0).toString());
    }

    @Test
    public void testOtherFiles() throws IOException
    {
        // Files that are not PELT files are ignored, and so is a directory with a name like one
        Path directory = TMP.newFolder().toPath();
        assertNonCanonical(0, Lists.mutable.empty(), directory);
        Files.write(directory.resolve("a.txt"), "a".getBytes(StandardCharsets.UTF_8));
        Files.write(directory.resolve("pelt"), "b".getBytes(StandardCharsets.UTF_8));
        Files.createDirectory(directory.resolve("c.pelt"));
        assertNonCanonical(0, Lists.mutable.empty(), directory);
    }

    @Test
    public void testNoSuchDirectoryOrJar() throws IOException
    {
        Path directory = TMP.newFolder().toPath();
        Path missing = directory.resolve("missing.jar");
        UncheckedIOException e1 = Assert.assertThrows(UncheckedIOException.class, () -> checker.check(missing, file -> Assert.fail(file.toString())));
        Assert.assertTrue(e1.getMessage(), e1.getMessage().startsWith("Error checking " + missing + ": "));
        Assert.assertTrue(e1.getCause().toString(), (e1.getCause() instanceof NoSuchFileException) || (e1.getCause() instanceof FileNotFoundException));

        Path notJar = Files.write(directory.resolve("not.jar"), "not a jar".getBytes(StandardCharsets.UTF_8));
        UncheckedIOException e2 = Assert.assertThrows(UncheckedIOException.class, () -> checker.check(notJar, file -> Assert.fail(file.toString())));
        Assert.assertTrue(e2.getCause().toString(), e2.getCause() instanceof ZipException);
    }

    /**
     * Change every file of the corpus case that has files of all types in all versions, and check that the checker reports
     * those that it should, with the content that they had.
     */
    private void testAllFiles(BiFunction<PeltFile, byte[], byte[]> change, Predicate<PeltFile> expectNonCanonical, NonCanonicalPeltFile.Kind expectedKind, String expectedDescription) throws IOException
    {
        int total = 0;
        for (PeltCorpusCase.FileSet fileSet : getFormsFileSets())
        {
            MutableSortedMap<String, byte[]> original = fileSet.read();
            MutableSortedMap<String, PeltFile> originalFiles = original.collectValues((path, bytes) -> reader.read(bytes));
            Assert.assertEquals(Sets.mutable.with(PeltFileType.values()), originalFiles.valuesView().collect(PeltFile::getType).toSet());

            MutableSortedMap<String, byte[]> changed = SortedMaps.mutable.empty();
            MutableList<String> expected = Lists.mutable.empty();
            original.forEachKeyValue((path, bytes) ->
            {
                PeltFile file = originalFiles.get(path);
                changed.put(path, change.apply(file, bytes));
                if (expectNonCanonical.test(file))
                {
                    expected.add(path + ": " + expectedDescription + " (version " + file.getVersion() + ")");
                }
            });
            assertNonCanonical(changed.size(), expected, writeZip(changed));
            checker.check(writeDirectory(changed), file ->
            {
                Assert.assertSame(file.toString(), expectedKind, file.getKind());
                Assert.assertEquals(file.toString(), originalFiles.get(file.getPath()).getContent(), file.getFile().getContent());
                Assert.assertNull(file.toString(), file.getError());
            });
            total += expected.size();
        }
        Assert.assertTrue(total > 0);
    }

    private static MutableList<PeltCorpusCase.FileSet> getFormsFileSets() throws IOException
    {
        MutableList<PeltCorpusCase.FileSet> fileSets = corpus.detect(corpusCase -> "forms".equals(corpusCase.getName())).getFileSets();
        Assert.assertEquals(3, fileSets.size());
        return fileSets;
    }

    private static boolean isCompressed(PeltFile file)
    {
        return file.getVersion() == ((file.getType() == PeltFileType.ELEMENT) ? 2 : 3);
    }

    /**
     * Put an empty stored block before the deflate stream of a compressed file. That gives another deflate stream for the
     * same payload, and one that the canonical encoder never writes. Other files are left alone.
     */
    private static byte[] compressDifferently(PeltFile file, byte[] bytes)
    {
        if (!isCompressed(file))
        {
            return bytes;
        }
        int headerLength = (file.getType() == PeltFileType.ELEMENT) ? 16 : 12;
        return ByteBuffer.allocate(bytes.length + 5)
                .put(bytes, 0, headerLength)
                .put(new byte[]{0, 0, 0, -1, -1})
                .put(bytes, headerLength, bytes.length - headerLength)
                .array();
    }

    private static byte[] append(byte[] bytes, byte[] more)
    {
        return ByteBuffer.allocate(bytes.length + more.length).put(bytes).put(more).array();
    }

    private static int indexOf(byte[] bytes, byte[] part)
    {
        for (int i = 0; i <= bytes.length - part.length; i++)
        {
            if (Arrays.equals(part, Arrays.copyOfRange(bytes, i, i + part.length)))
            {
                return i;
            }
        }
        return -1;
    }

    private static Path writeZip(MutableSortedMap<String, byte[]> files) throws IOException
    {
        Path zip = TMP.newFolder().toPath().resolve("files.zip");
        PeltCorpusCase.writeZip(zip, files);
        return zip;
    }

    private static Path writeDirectory(MutableSortedMap<String, byte[]> files) throws IOException
    {
        Path directory = TMP.newFolder().toPath();
        for (String path : files.keysView())
        {
            Path file = directory.resolve(path);
            Files.createDirectories(file.getParent());
            Files.write(file, files.get(path));
        }
        return directory;
    }

    private static void assertNonCanonical(int expectedCount, MutableList<String> expectedNonCanonical, Path directoryOrJar)
    {
        MutableList<String> nonCanonical = Lists.mutable.empty();
        int count = checker.check(directoryOrJar, file -> nonCanonical.add(file.toString()));
        Assert.assertEquals(expectedNonCanonical, nonCanonical);
        Assert.assertEquals(expectedCount, count);
    }
}
