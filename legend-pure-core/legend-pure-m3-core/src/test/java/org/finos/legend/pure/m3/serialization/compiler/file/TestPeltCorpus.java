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
import org.eclipse.collections.api.map.sorted.MutableSortedMap;
import org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementComparer;
import org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementSerializer;
import org.finos.legend.pure.m3.serialization.compiler.element.SerializableConcreteElement;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ElementBackReferenceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleBackReferenceIndex;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleExternalReferenceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleFunctionNameMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleManifest;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataSerializer;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleSourceMetadata;
import org.finos.legend.pure.m3.serialization.runtime.PureRuntime;
import org.junit.AfterClass;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.ClassRule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Objects;

/**
 * Tests of the Java implementation against the PELT corpus, which the README.md in its directory describes. A failure in
 * content that is intended calls for a run of {@link PeltCorpusUpdater}. One in encoding alone breaks a version of the
 * format.
 */
@RunWith(Parameterized.class)
public class TestPeltCorpus
{
    private static final int MAX_DIFFERENCES = 10;

    @ClassRule
    public static TemporaryFolder TMP = new TemporaryFolder();

    private static ConcreteElementSerializer elementSerializer;
    private static ModuleMetadataSerializer moduleSerializer;
    private static PeltFileReader reader;
    private static PeltFileEncoder encoder;
    private static PureRuntime runtime;

    private final PeltCorpusCase corpusCase;

    public TestPeltCorpus(PeltCorpusCase corpusCase)
    {
        this.corpusCase = corpusCase;
    }

    @Parameterized.Parameters(name = "{0}")
    public static Iterable<PeltCorpusCase> getCases() throws IOException, URISyntaxException
    {
        Path corpus = Paths.get(Objects.requireNonNull(TestPeltCorpus.class.getResource("/pelt-corpus")).toURI());
        MutableList<PeltCorpusCase> cases = PeltCorpusCase.findCases(corpus);
        Assert.assertTrue(cases.notEmpty());
        return cases;
    }

    @BeforeClass
    public static void setUp() throws IOException, URISyntaxException
    {
        runtime = PeltCorpusCase.compile(Lists.mutable.withAll(getCases()));
        elementSerializer = ConcreteElementSerializer.builder(runtime.getProcessorSupport()).withLoadedExtensions().build();
        moduleSerializer = ModuleMetadataSerializer.builder().withLoadedExtensions().build();
        reader = PeltFileReader.builder().withSerializers(elementSerializer.getDeserializer(), moduleSerializer).build();
        encoder = new PeltFileEncoder(elementSerializer, moduleSerializer);
    }

    @AfterClass
    public static void tearDown()
    {
        runtime = null;
    }

    @Test
    public void testText() throws IOException
    {
        String text = this.corpusCase.readText();
        Assert.assertEquals(text, PeltCorpusCase.toText(PeltCorpusCase.toForms(text)));
    }

    @Test
    public void testContentDigests() throws IOException
    {
        Assert.assertEquals(this.corpusCase.readContentDigests(), PeltCorpusCase.toContentDigests(PeltCorpusCase.toForms(this.corpusCase.readText())));
    }

    @Test
    public void testFileNames() throws IOException
    {
        FilePathProvider filePathProvider = FilePathProvider.builder().withLoadedExtensions().build();
        MutableSortedMap<String, Object> forms = PeltCorpusCase.toForms(this.corpusCase.readText());
        MutableList<String> modules = forms.valuesView().selectInstancesOf(ModuleManifest.class).collect(ModuleManifest::getModuleName).toList();
        forms.forEachKeyValue((path, form) -> Assert.assertTrue(path, getFileNames(filePathProvider, modules, form).contains(path)));
    }

    @Test
    public void testDecode() throws IOException
    {
        MutableSortedMap<String, Object> forms = PeltCorpusCase.toForms(this.corpusCase.readText());
        for (PeltCorpusCase.FileSet fileSet : this.corpusCase.getFileSets())
        {
            MutableSortedMap<String, byte[]> files = fileSet.read();
            Assert.assertEquals(fileSet.toString(), forms.keySet(), files.keySet());
            files.forEachKeyValue((path, bytes) ->
            {
                String message = fileSet + ": " + path;
                PeltFile file = reader.read(bytes);
                Assert.assertEquals(message, fileSet.getVersion(file.getContent()), file.getVersion());
                Assert.assertEquals(message, PeltTextWriter.write(forms.get(path)), PeltTextWriter.write(file.getContent()));
            });
        }
    }

    @Test
    public void testEncode() throws IOException
    {
        MutableSortedMap<String, Object> forms = PeltCorpusCase.toForms(this.corpusCase.readText());
        for (PeltCorpusCase.FileSet fileSet : this.corpusCase.getFileSets())
        {
            fileSet.read().forEachKeyValue((path, bytes) ->
                    Assert.assertArrayEquals(fileSet + ": " + path, bytes, encoder.encode(forms.get(path), fileSet.getVersion(forms.get(path)))));
        }
    }

    @Test
    public void testCompile() throws IOException
    {
        Assume.assumeTrue("The case has no sources", this.corpusCase.hasSources());

        Path actual = TMP.newFile(this.corpusCase.getName() + ".zip").toPath();
        PeltCorpusCase.writeZip(actual, this.corpusCase.serialize(runtime));
        Path expected = this.corpusCase.getFileSet(elementSerializer.getDefaultVersion(), moduleSerializer.getDefaultVersion()).getZip();

        MutableList<String> differences = Lists.mutable.empty();
        int count = new PeltFileComparer(reader).compare(expected, actual, difference ->
        {
            differences.add(difference.toString());
            if ((difference.getKind() == PeltFileDifference.Kind.DIFFERENT_CONTENT) && (difference.getFirst().getContent() instanceof SerializableConcreteElement))
            {
                ConcreteElementComparer.compare((SerializableConcreteElement) difference.getFirst().getContent(), (SerializableConcreteElement) difference.getSecond().getContent(),
                        elementDifference -> differences.add("  " + elementDifference));
            }
        });
        Assert.assertTrue(count > 0);
        if (differences.notEmpty())
        {
            Assert.fail("The compiled files (second) are not the expected ones (first):" + differences.take(MAX_DIFFERENCES).makeString("\n", "\n", "") +
                    ((differences.size() > MAX_DIFFERENCES) ? ("\n... and " + (differences.size() - MAX_DIFFERENCES) + " more lines") : ""));
        }
    }

    // The names that a file may have, given its form. Back references do not say which module refers back.
    private static ListIterable<String> getFileNames(FilePathProvider filePathProvider, ListIterable<String> modules, Object form)
    {
        if (form instanceof SerializableConcreteElement)
        {
            return Lists.fixedSize.with(filePathProvider.getElementResourceName(((SerializableConcreteElement) form).getPath()));
        }
        if (form instanceof ModuleManifest)
        {
            return Lists.fixedSize.with(filePathProvider.getModuleManifestResourceName(((ModuleManifest) form).getModuleName()));
        }
        if (form instanceof ModuleSourceMetadata)
        {
            return Lists.fixedSize.with(filePathProvider.getModuleSourceMetadataResourceName(((ModuleSourceMetadata) form).getModuleName()));
        }
        if (form instanceof ModuleExternalReferenceMetadata)
        {
            return Lists.fixedSize.with(filePathProvider.getModuleExternalReferenceMetadataResourceName(((ModuleExternalReferenceMetadata) form).getModuleName()));
        }
        if (form instanceof ModuleBackReferenceIndex)
        {
            return Lists.fixedSize.with(filePathProvider.getModuleBackReferenceIndexResourceName(((ModuleBackReferenceIndex) form).getModuleName()));
        }
        if (form instanceof ModuleFunctionNameMetadata)
        {
            return Lists.fixedSize.with(filePathProvider.getModuleFunctionNameMetadataResourceName(((ModuleFunctionNameMetadata) form).getModuleName()));
        }
        String elementPath = ((ElementBackReferenceMetadata) form).getElementPath();
        return modules.collect(module -> filePathProvider.getModuleElementBackReferenceMetadataResourceName(module, elementPath));
    }
}
