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

import org.eclipse.collections.api.factory.SortedMaps;
import org.eclipse.collections.api.map.sorted.MutableSortedMap;
import org.eclipse.collections.api.set.primitive.MutableIntSet;
import org.eclipse.collections.impl.factory.primitive.IntSets;
import org.finos.legend.pure.m3.navigation.M3ProcessorSupport;
import org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementSerializer;
import org.finos.legend.pure.m3.serialization.compiler.element.SerializableConcreteElement;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ConcreteElementMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleBackReferenceIndex;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleManifest;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataSerializer;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleSourceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.SourceMetadata;
import org.finos.legend.pure.m4.ModelRepository;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Arrays;

/**
 * Writes compiled modules as cases of the PELT corpus, each in a directory with the module's name. The modules are found
 * on the class path: their definitions, their sources, and the files that they were compiled to. Nothing is compiled
 * again, so a case has the very files that the module's jar has.
 * <p>
 * The build of legend-pure-pelt-conformance runs this for legend-pure's own modules. Their cases are too large to check
 * in, so they are only in the zip file that it publishes.
 */
public class PeltCorpusModuleWriter
{
    private final ClassLoader classLoader;
    private final FilePathProvider filePathProvider;
    private final PeltFileReader reader;
    private final PeltFileEncoder encoder;

    PeltCorpusModuleWriter(ClassLoader classLoader)
    {
        this.classLoader = classLoader;
        this.filePathProvider = FilePathProvider.builder().withLoadedExtensions().build();
        // The graph is empty, since this encodes only what it has read from files
        ConcreteElementSerializer elementSerializer = ConcreteElementSerializer.builder(new M3ProcessorSupport(new ModelRepository())).withLoadedExtensions().build();
        ModuleMetadataSerializer moduleSerializer = ModuleMetadataSerializer.builder().withLoadedExtensions().build();
        this.reader = PeltFileReader.builder().withSerializers(elementSerializer.getDeserializer(), moduleSerializer).build();
        this.encoder = new PeltFileEncoder(elementSerializer, moduleSerializer);
    }

    /**
     * Write cases for modules.
     *
     * @param args the directory for the cases, and the names of the modules
     */
    public static void main(String[] args) throws IOException
    {
        PeltCorpusModuleWriter writer = new PeltCorpusModuleWriter(PeltCorpusModuleWriter.class.getClassLoader());
        for (String module : Arrays.asList(args).subList(1, args.length))
        {
            writer.write(Paths.get(args[0]), module);
        }
    }

    /**
     * Write the case for a module. This replaces the case if there is one already.
     */
    void write(Path directory, String module) throws IOException
    {
        // The module's metadata names everything else that the module has
        MutableSortedMap<String, byte[]> files = SortedMaps.mutable.empty();
        ModuleManifest manifest = (ModuleManifest) readFile(files, this.filePathProvider.getModuleManifestResourceName(module));
        ModuleSourceMetadata sourceMetadata = (ModuleSourceMetadata) readFile(files, this.filePathProvider.getModuleSourceMetadataResourceName(module));
        ModuleBackReferenceIndex backReferenceIndex = (ModuleBackReferenceIndex) readFile(files, this.filePathProvider.getModuleBackReferenceIndexResourceName(module));
        readFile(files, this.filePathProvider.getModuleExternalReferenceMetadataResourceName(module));
        readFile(files, this.filePathProvider.getModuleFunctionNameMetadataResourceName(module));
        for (ConcreteElementMetadata element : manifest.getElements())
        {
            readFile(files, this.filePathProvider.getElementResourceName(element.getPath()));
        }
        for (String elementPath : backReferenceIndex.getElementPaths())
        {
            readFile(files, this.filePathProvider.getModuleElementBackReferenceMetadataResourceName(module, elementPath));
        }

        Path caseDirectory = directory.resolve(module);
        delete(caseDirectory);
        PeltCorpusCase corpusCase = PeltCorpusCase.create(caseDirectory);
        writeSources(corpusCase.getSourcesDirectory(), module, sourceMetadata);
        writeFiles(corpusCase, module, files);
    }

    private void writeSources(Path directory, String module, ModuleSourceMetadata sourceMetadata) throws IOException
    {
        // The definition of platform has a name of its own
        String definition = "platform".equals(module) ? "platform.json" : (module + ".definition.json");
        Files.createDirectories(directory);
        Files.write(directory.resolve(module + ".definition.json"), readResource(definition));
        for (SourceMetadata source : sourceMetadata.getSources())
        {
            // A source ID is a slash, the name of the module, and the path of the source in the module
            String name = source.getSourceId().substring(1);
            Path file = directory.resolve(name);
            Files.createDirectories(file.getParent());
            Files.write(file, readResource(name));
        }
    }

    private void writeFiles(PeltCorpusCase corpusCase, String module, MutableSortedMap<String, byte[]> files) throws IOException
    {
        MutableIntSet elementVersions = IntSets.mutable.empty();
        MutableIntSet metadataVersions = IntSets.mutable.empty();
        StringBuilder contentDigests = new StringBuilder();

        // The text of a large module takes far more memory than its files, so this has the text of one file at a time
        try (Writer writer = corpusCase.newTextWriter())
        {
            PeltCorpusCase.TextAppender textAppender = new PeltCorpusCase.TextAppender(writer);
            for (String path : files.keysView())
            {
                byte[] bytes = files.get(path);
                PeltFile file = this.reader.read(bytes);
                String text = PeltTextWriter.write(file.getContent());
                if (!Arrays.equals(bytes, this.encoder.encode(PeltTextReader.read(text), file.getVersion())))
                {
                    throw new IllegalStateException("The text of " + path + " does not give the same file");
                }
                textAppender.append(path, text);
                PeltCorpusCase.appendContentDigest(contentDigests, path, file.getContent());
                ((file.getContent() instanceof SerializableConcreteElement) ? elementVersions : metadataVersions).add(file.getVersion());
            }
            textAppender.finish();
        }
        corpusCase.writeContentDigests(contentDigests.toString());

        if ((elementVersions.size() != 1) || (metadataVersions.size() != 1))
        {
            throw new IllegalStateException("The files of " + module + " have element versions " + elementVersions + " and metadata versions " + metadataVersions);
        }
        corpusCase.getFileSet(elementVersions.min(), metadataVersions.min()).write(files);
    }

    private Object readFile(MutableSortedMap<String, byte[]> files, String name) throws IOException
    {
        byte[] bytes = readResource(name);
        if (files.put(name, bytes) != null)
        {
            throw new IOException("Multiple files with the name " + name);
        }
        return this.reader.read(bytes).getContent();
    }

    private byte[] readResource(String name) throws IOException
    {
        try (InputStream stream = this.classLoader.getResourceAsStream(name))
        {
            if (stream == null)
            {
                throw new IOException("Cannot find " + name + " on the class path");
            }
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

    private static void delete(Path directory) throws IOException
    {
        if (Files.exists(directory))
        {
            Files.walkFileTree(directory, new SimpleFileVisitor<Path>()
            {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException
                {
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException e) throws IOException
                {
                    if (e != null)
                    {
                        throw e;
                    }
                    Files.delete(dir);
                    return FileVisitResult.CONTINUE;
                }
            });
        }
    }
}
