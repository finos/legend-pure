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
import org.eclipse.collections.api.factory.SortedMaps;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.map.sorted.MutableSortedMap;
import org.junit.Assert;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Objects;
import java.util.stream.Stream;

public class TestPeltCorpusModuleWriter
{
    @Rule
    public final TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void testCasesOfOneModule() throws IOException, URISyntaxException
    {
        // From the jar of its module, each of these cases must come out as it is in the corpus
        for (String name : Lists.fixedSize.with("collections", "dates", "elements", "line_endings", "names", "numbers", "strings"))
        {
            Path expected = getCorpus().resolve(name);
            String module = "corpus_" + name;
            Path directory = this.tmp.newFolder().toPath();
            write(directory, module, writeJar(PeltCorpusCase.create(expected), true));

            MutableSortedMap<String, byte[]> expectedFiles = readDirectory(expected);
            MutableSortedMap<String, byte[]> actualFiles = readDirectory(directory.resolve(module));
            Assert.assertEquals(name, expectedFiles.keySet(), actualFiles.keySet());
            expectedFiles.forEachKeyValue((path, bytes) -> Assert.assertArrayEquals(name + "/" + path, bytes, actualFiles.get(path)));
        }
    }

    @Test
    public void testReplaceCase() throws IOException, URISyntaxException
    {
        Path directory = this.tmp.newFolder().toPath();
        Path stale = directory.resolve("corpus_numbers").resolve("sources").resolve("corpus_numbers").resolve("stale.pure");
        Files.createDirectories(stale.getParent());
        Files.createFile(stale);
        write(directory, "corpus_numbers", writeJar(PeltCorpusCase.create(getCorpus().resolve("numbers")), true));
        Assert.assertEquals(readDirectory(getCorpus().resolve("numbers")).keySet(), readDirectory(directory.resolve("corpus_numbers")).keySet());
    }

    @Test
    public void testMissingFiles() throws IOException, URISyntaxException
    {
        PeltCorpusCase corpusCase = PeltCorpusCase.create(getCorpus().resolve("numbers"));
        IOException noModule = Assert.assertThrows(IOException.class, () -> write(this.tmp.newFolder().toPath(), "corpus_other", writeJar(corpusCase, true)));
        Assert.assertEquals("Cannot find org/finos/legend/pure/module/corpus_other.pmf on the class path", noModule.getMessage());

        IOException noSource = Assert.assertThrows(IOException.class, () -> write(this.tmp.newFolder().toPath(), "corpus_numbers", writeJar(corpusCase, false)));
        Assert.assertEquals("Cannot find corpus_numbers/numbers.pure on the class path", noSource.getMessage());
    }

    private static Path getCorpus() throws URISyntaxException
    {
        return Paths.get(Objects.requireNonNull(TestPeltCorpusModuleWriter.class.getResource("/pelt-corpus")).toURI());
    }

    private static void write(Path directory, String module, Path jar) throws IOException
    {
        try (URLClassLoader classLoader = new URLClassLoader(new URL[]{jar.toUri().toURL()}, null))
        {
            new PeltCorpusModuleWriter(classLoader).write(directory, module);
        }
    }

    // Write a jar with the files of a case, the definition of its module, and its sources if they are wanted
    private Path writeJar(PeltCorpusCase corpusCase, boolean withSources) throws IOException
    {
        MutableSortedMap<String, byte[]> entries = corpusCase.getFileSet(2, 3).read();
        entries.putAll(readDirectory(corpusCase.getSourcesDirectory()).select((path, bytes) -> withSources || path.endsWith(".json")));
        Path jar = this.tmp.newFile(corpusCase.getName() + entries.size() + ".jar").toPath();
        PeltCorpusCase.writeZip(jar, entries);
        return jar;
    }

    private static MutableSortedMap<String, byte[]> readDirectory(Path directory) throws IOException
    {
        MutableList<Path> paths = Lists.mutable.empty();
        try (Stream<Path> stream = Files.walk(directory))
        {
            stream.filter(Files::isRegularFile).forEach(paths::add);
        }
        MutableSortedMap<String, byte[]> files = SortedMaps.mutable.empty();
        for (Path path : paths)
        {
            files.put(directory.relativize(path).toString().replace('\\', '/'), Files.readAllBytes(path));
        }
        return files;
    }
}
