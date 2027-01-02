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

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.eclipse.collections.api.RichIterable;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.SortedMaps;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.map.sorted.MutableSortedMap;
import org.finos.legend.pure.m3.serialization.compiler.PureCompilerSerializer;
import org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementSerializer;
import org.finos.legend.pure.m3.serialization.compiler.element.ContentDigest;
import org.finos.legend.pure.m3.serialization.compiler.element.SerializableConcreteElement;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataGenerator;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataSerializer;
import org.finos.legend.pure.m3.serialization.filesystem.repository.CodeRepository;
import org.finos.legend.pure.m3.serialization.filesystem.repository.CodeRepositoryProviderHelper;
import org.finos.legend.pure.m3.serialization.filesystem.usercodestorage.RepositoryCodeStorage;
import org.finos.legend.pure.m3.serialization.filesystem.usercodestorage.classpath.ClassLoaderCodeStorage;
import org.finos.legend.pure.m3.serialization.filesystem.usercodestorage.composite.CompositeCodeStorage;
import org.finos.legend.pure.m3.serialization.filesystem.usercodestorage.empty.EmptyCodeStorage;
import org.finos.legend.pure.m3.serialization.filesystem.usercodestorage.fs.FSCodeStorage;
import org.finos.legend.pure.m3.serialization.runtime.PureRuntime;
import org.finos.legend.pure.m3.serialization.runtime.PureRuntimeBuilder;
import org.finos.legend.pure.m4.tools.SafeAppendable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * A case of the PELT corpus, which is in the test resources, in the directory {@code pelt-corpus}. The README.md there
 * describes the corpus and the files of a case.
 */
class PeltCorpusCase
{
    private static final String SOURCES = "sources";
    private static final String TEXT = "text.json";
    private static final String CONTENT_DIGESTS = "content-digests.txt";
    private static final Pattern FILES = Pattern.compile("files-element(\\d+)-metadata(\\d+)\\.zip");

    private final Path directory;

    private PeltCorpusCase(Path directory)
    {
        this.directory = directory;
    }

    static MutableList<PeltCorpusCase> findCases(Path corpus) throws IOException
    {
        MutableList<PeltCorpusCase> cases = Lists.mutable.empty();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(corpus, Files::isDirectory))
        {
            stream.forEach(directory -> cases.add(new PeltCorpusCase(directory)));
        }
        return cases.sortThisBy(PeltCorpusCase::getName);
    }

    /**
     * Create a case with nothing in it yet.
     */
    static PeltCorpusCase create(Path directory) throws IOException
    {
        Files.createDirectories(directory);
        return new PeltCorpusCase(directory);
    }

    String getName()
    {
        return this.directory.getFileName().toString();
    }

    @Override
    public String toString()
    {
        return getName();
    }

    /**
     * Whether the case has sources. A case without them has forms that no source compiles to.
     */
    boolean hasSources()
    {
        return Files.isDirectory(getSourcesDirectory());
    }

    Path getSourcesDirectory()
    {
        return this.directory.resolve(SOURCES);
    }

    private RichIterable<CodeRepository> getModules()
    {
        return CodeRepositoryProviderHelper.findCodeRepositories(getSourcesDirectory());
    }

    /**
     * Compile platform and the modules of all the given cases that have sources.
     */
    static PureRuntime compile(RichIterable<PeltCorpusCase> cases)
    {
        MutableList<RepositoryCodeStorage> codeStorages = Lists.mutable.with(new ClassLoaderCodeStorage(CodeRepositoryProviderHelper.findPlatformCodeRepository()));
        cases.select(PeltCorpusCase::hasSources).forEach(c -> c.getModules().forEach(module ->
        {
            // A module without sources has no directory
            Path moduleDirectory = c.getSourcesDirectory().resolve(module.getName());
            codeStorages.add(Files.isDirectory(moduleDirectory) ? new FSCodeStorage(module, moduleDirectory) : new EmptyCodeStorage(module));
        }));
        return new PureRuntimeBuilder(new CompositeCodeStorage(codeStorages)).setTransactionalByDefault(false).buildAndInitialize();
    }

    /**
     * Write the files of the modules of this case, with the default versions, from a runtime that has compiled them.
     */
    MutableSortedMap<String, byte[]> serialize(PureRuntime runtime) throws IOException
    {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zipStream = new ZipOutputStream(bytes))
        {
            PureCompilerSerializer.builder()
                    .withFileSerializer(FileSerializer.builder()
                            .withFilePathProvider(FilePathProvider.builder().withLoadedExtensions().build())
                            .withSerializers(ConcreteElementSerializer.builder(runtime.getProcessorSupport()).withLoadedExtensions().build(), ModuleMetadataSerializer.builder().withLoadedExtensions().build())
                            .build())
                    .withModuleMetadataGenerator(ModuleMetadataGenerator.fromPureRuntime(runtime))
                    .withProcessorSupport(runtime.getProcessorSupport())
                    .build()
                    .serializeModules(zipStream, getModules().collect(CodeRepository::getName));
        }
        return readZip(new ByteArrayInputStream(bytes.toByteArray()));
    }

    /**
     * The sets of expected files. Each has the same forms, in files of other versions.
     */
    MutableList<FileSet> getFileSets() throws IOException
    {
        MutableList<FileSet> fileSets = Lists.mutable.empty();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(this.directory))
        {
            stream.forEach(path ->
            {
                Matcher matcher = FILES.matcher(path.getFileName().toString());
                if (matcher.matches())
                {
                    fileSets.add(new FileSet(path, Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2))));
                }
            });
        }
        return fileSets.sortThisBy(FileSet::toString);
    }

    FileSet getFileSet(int elementVersion, int metadataVersion)
    {
        return new FileSet(this.directory.resolve("files-element" + elementVersion + "-metadata" + metadataVersion + ".zip"), elementVersion, metadataVersion);
    }

    String readText() throws IOException
    {
        return readString(this.directory.resolve(TEXT));
    }

    void writeText(String text) throws IOException
    {
        writeIfDifferent(this.directory.resolve(TEXT), text);
    }

    /**
     * Open a writer for text that is too large for {@link #writeText}. A {@link TextAppender} gives it its layout.
     */
    Writer newTextWriter() throws IOException
    {
        return Files.newBufferedWriter(this.directory.resolve(TEXT), StandardCharsets.UTF_8);
    }

    String readContentDigests() throws IOException
    {
        return readString(this.directory.resolve(CONTENT_DIGESTS));
    }

    void writeContentDigests(String digests) throws IOException
    {
        writeIfDifferent(this.directory.resolve(CONTENT_DIGESTS), digests);
    }

    /**
     * Read forms from the text of a case: a JSON object that has the path of each file as a key, and the text encoding of
     * the file's form as its value.
     */
    static MutableSortedMap<String, Object> toForms(String text) throws IOException
    {
        JsonNode node = new ObjectMapper().reader()
                .with(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .readTree(text);
        MutableSortedMap<String, Object> forms = SortedMaps.mutable.empty();
        node.fieldNames().forEachRemaining(path ->
        {
            try
            {
                forms.put(path, PeltTextReader.read(node.get(path).toString()));
            }
            catch (RuntimeException e)
            {
                throw new RuntimeException("Error reading the text of " + path + ": " + e.getMessage(), e);
            }
        });
        return forms;
    }

    /**
     * Write the text of a case, which {@link TextAppender} describes.
     */
    static String toText(MutableSortedMap<String, ?> forms)
    {
        StringBuilder builder = new StringBuilder();
        TextAppender appender = new TextAppender(builder);
        forms.forEachKeyValue((path, form) -> appender.append(path, PeltTextWriter.write(form)));
        appender.finish();
        return builder.toString();
    }

    /**
     * Writes the text of a case one form at a time. The text of each form is just as {@link PeltTextWriter} writes it,
     * apart from the key before it and the comma after it. The paths of files need no escapes.
     */
    static class TextAppender
    {
        private final SafeAppendable appendable;
        private boolean first = true;

        TextAppender(Appendable appendable)
        {
            this.appendable = SafeAppendable.wrap(appendable);
        }

        /**
         * Append a form.
         *
         * @param path path of the file, which must come after those of the forms before it
         * @param text text of the form, which ends with a newline
         */
        void append(String path, String text)
        {
            this.appendable.append(this.first ? "{\n" : ",\n").append('"').append(path).append("\": ").append(text, 0, text.length() - 1);
            this.first = false;
        }

        void finish()
        {
            this.appendable.append("\n}\n");
        }
    }

    /**
     * Compute the content digests of the elements among some forms: a line for each, with the digest in hexadecimal, two
     * spaces, and the path of the element's file.
     */
    static String toContentDigests(MutableSortedMap<String, ?> forms)
    {
        StringBuilder builder = new StringBuilder();
        forms.forEachKeyValue((path, form) -> appendContentDigest(builder, path, form));
        return builder.toString();
    }

    /**
     * Append the line for a form to a case's content digests, if the form is that of an element.
     */
    static void appendContentDigest(StringBuilder builder, String path, Object form)
    {
        if (form instanceof SerializableConcreteElement)
        {
            for (byte b : ContentDigest.compute((SerializableConcreteElement) form))
            {
                builder.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            }
            builder.append("  ").append(path).append('\n');
        }
    }

    private static String readString(Path path) throws IOException
    {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    private static void writeIfDifferent(Path path, String string) throws IOException
    {
        if (!Files.exists(path) || !string.equals(readString(path)))
        {
            Files.write(path, string.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static MutableSortedMap<String, byte[]> readZip(InputStream stream) throws IOException
    {
        MutableSortedMap<String, byte[]> files = SortedMaps.mutable.empty();
        byte[] buffer = new byte[8192];
        try (ZipInputStream zipStream = new ZipInputStream(stream))
        {
            for (ZipEntry entry = zipStream.getNextEntry(); entry != null; entry = zipStream.getNextEntry())
            {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                int read;
                while ((read = zipStream.read(buffer)) != -1)
                {
                    bytes.write(buffer, 0, read);
                }
                if (files.put(entry.getName(), bytes.toByteArray()) != null)
                {
                    throw new IOException("Multiple entries for " + entry.getName());
                }
            }
        }
        return files;
    }

    /**
     * Files with the forms of a case, written with one element version and one metadata version.
     */
    static class FileSet
    {
        private final Path zip;
        private final int elementVersion;
        private final int metadataVersion;

        private FileSet(Path zip, int elementVersion, int metadataVersion)
        {
            this.zip = zip;
            this.elementVersion = elementVersion;
            this.metadataVersion = metadataVersion;
        }

        Path getZip()
        {
            return this.zip;
        }

        int getVersion(Object form)
        {
            return (form instanceof SerializableConcreteElement) ? this.elementVersion : this.metadataVersion;
        }

        MutableSortedMap<String, byte[]> read() throws IOException
        {
            try (InputStream stream = Files.newInputStream(this.zip))
            {
                return readZip(stream);
            }
        }

        /**
         * Write the zip file, unless it already holds these files. The entries are not compressed, since most PELT files
         * are, and all have the same time, so that the zip file depends on nothing but the files in it.
         */
        void write(MutableSortedMap<String, byte[]> files) throws IOException
        {
            if (Files.exists(this.zip) && (Files.size(this.zip) > 0))
            {
                MutableSortedMap<String, byte[]> current = read();
                if (current.keySet().equals(files.keySet()) && files.keysView().allSatisfy(path -> Arrays.equals(files.get(path), current.get(path))))
                {
                    return;
                }
            }
            writeZip(this.zip, files);
        }

        @Override
        public String toString()
        {
            return this.zip.getFileName().toString();
        }
    }

    static void writeZip(Path zip, MutableSortedMap<String, byte[]> files) throws IOException
    {
        try (ZipOutputStream zipStream = new ZipOutputStream(Files.newOutputStream(zip)))
        {
            zipStream.setMethod(ZipOutputStream.STORED);
            for (Map.Entry<String, byte[]> file : files.entrySet())
            {
                CRC32 crc = new CRC32();
                crc.update(file.getValue());
                ZipEntry entry = new ZipEntry(file.getKey());
                entry.setTime(0L);
                entry.setSize(file.getValue().length);
                entry.setCrc(crc.getValue());
                zipStream.putNextEntry(entry);
                zipStream.write(file.getValue());
                zipStream.closeEntry();
            }
        }
    }
}
