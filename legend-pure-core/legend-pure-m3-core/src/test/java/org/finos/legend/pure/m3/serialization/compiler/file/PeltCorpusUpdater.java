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
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.map.sorted.MutableSortedMap;
import org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementSerializer;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataSerializer;
import org.finos.legend.pure.m3.serialization.runtime.PureRuntime;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Writes the expected files of the PELT corpus. For a case with sources, it compiles them, and writes everything else
 * from the result. For a case without sources, it reads the text, which is written by hand, and writes the rest, and the
 * text again in its proper layout. Files that are already right are left alone.
 * <p>
 * Run it after a change to the corpus, or one that is meant to change what the compiler or a serializer writes, and
 * review what changes in the text. The README.md of the corpus has the command.
 */
public class PeltCorpusUpdater
{
    public static void main(String[] args) throws IOException
    {
        update(Paths.get(args[0]));
    }

    private static void update(Path corpus) throws IOException
    {
        MutableList<PeltCorpusCase> cases = PeltCorpusCase.findCases(corpus);
        PureRuntime runtime = PeltCorpusCase.compile(cases);

        ConcreteElementSerializer elementSerializer = ConcreteElementSerializer.builder(runtime.getProcessorSupport()).withLoadedExtensions().build();
        ModuleMetadataSerializer moduleSerializer = ModuleMetadataSerializer.builder().withLoadedExtensions().build();
        PeltFileEncoder encoder = new PeltFileEncoder(elementSerializer, moduleSerializer);
        PeltFileReader reader = PeltFileReader.builder().withSerializers(elementSerializer.getDeserializer(), moduleSerializer).build();

        for (PeltCorpusCase corpusCase : cases)
        {
            MutableSortedMap<String, Object> forms = SortedMaps.mutable.empty();
            if (corpusCase.hasSources())
            {
                corpusCase.serialize(runtime).forEachKeyValue((path, bytes) -> forms.put(path, reader.read(bytes).getContent()));
            }
            else
            {
                forms.putAll(PeltCorpusCase.toForms(corpusCase.readText()));
            }
            corpusCase.writeText(PeltCorpusCase.toText(forms));
            corpusCase.writeContentDigests(PeltCorpusCase.toContentDigests(forms));

            // The set with the default versions, and any others that are already there
            MutableList<PeltCorpusCase.FileSet> fileSets = corpusCase.getFileSets();
            PeltCorpusCase.FileSet defaultFileSet = corpusCase.getFileSet(elementSerializer.getDefaultVersion(), moduleSerializer.getDefaultVersion());
            if (fileSets.noneSatisfy(fileSet -> fileSet.getZip().equals(defaultFileSet.getZip())))
            {
                fileSets.add(defaultFileSet);
            }
            for (PeltCorpusCase.FileSet fileSet : fileSets)
            {
                MutableSortedMap<String, byte[]> files = SortedMaps.mutable.empty();
                forms.forEachKeyValue((path, form) -> files.put(path, encoder.encode(form, fileSet.getVersion(form))));
                fileSet.write(files);
            }
        }
    }
}
