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

import org.eclipse.collections.api.factory.SortedSets;
import org.finos.legend.pure.m3.serialization.compiler.PeltFileType;
import org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementSerializer;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataSerializer;
import org.finos.legend.pure.m3.tools.CompressorPool;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.function.Consumer;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Checks whether the PELT files of a directory or jar are canonical. A file is canonical if writing its content again,
 * with the version that wrote the file, gives the same bytes. So the bytes of a canonical file depend on nothing but its
 * content and that version.
 * <p>
 * legend-pure 5.116.0 and earlier compressed files with the JDK's zlib, whose output depends on the environment. So
 * their compressed files are not canonical, but should differ only in their compression, which
 * {@link NonCanonicalPeltFile.Kind#DIFFERENT_COMPRESSION} tells from all other differences.
 */
public class PeltFileCanonicalityChecker
{
    private final PeltFileReader reader;
    private final PeltFileEncoder encoder;

    /**
     * Create a checker that reads and writes files with the given serializers. It writes only what it has read from
     * files, so the processor support of the element serializer can be for an empty graph.
     *
     * @param elementSerializer element serializer
     * @param moduleSerializer  module metadata serializer
     */
    public PeltFileCanonicalityChecker(ConcreteElementSerializer elementSerializer, ModuleMetadataSerializer moduleSerializer)
    {
        this.reader = PeltFileReader.builder().withSerializers(elementSerializer.getDeserializer(), moduleSerializer).build();
        this.encoder = new PeltFileEncoder(elementSerializer, moduleSerializer);
    }

    /**
     * Check the PELT files of a directory or jar. Every file that is not canonical is reported, in order of path. What is
     * reported holds the content of the file, so for large directories and jars it is best not to collect it all.
     * <p>
     * Nothing is reported if there are no PELT files, so check that the number of files is what it should be before
     * concluding that all are canonical.
     *
     * @param directoryOrJar       directory or jar
     * @param nonCanonicalConsumer consumer of files that are not canonical
     * @return number of PELT files in the directory or jar
     * @throws UncheckedIOException if there is an error in reading from the directory or jar; a file with bad content is
     *                              not such an error, but is reported as not canonical
     */
    public int check(Path directoryOrJar, Consumer<? super NonCanonicalPeltFile> nonCanonicalConsumer)
    {
        try (PeltFileSource source = PeltFileSource.open(directoryOrJar))
        {
            int count = 0;
            for (String path : SortedSets.mutable.withAll(source.getPaths()))
            {
                NonCanonicalPeltFile nonCanonical = checkFile(path, source.read(path));
                if (nonCanonical != null)
                {
                    nonCanonicalConsumer.accept(nonCanonical);
                }
                count++;
            }
            return count;
        }
        catch (IOException e)
        {
            throw new UncheckedIOException("Error checking " + directoryOrJar + ": " + e.getMessage(), e);
        }
    }

    private NonCanonicalPeltFile checkFile(String path, byte[] bytes)
    {
        PeltFile file;
        try
        {
            file = this.reader.read(bytes);
        }
        catch (RuntimeException e)
        {
            return new NonCanonicalPeltFile(path, NonCanonicalPeltFile.Kind.UNREADABLE, null, e);
        }

        byte[] canonicalBytes;
        try
        {
            canonicalBytes = this.encoder.encode(file.getContent(), file.getVersion());
        }
        catch (RuntimeException e)
        {
            return new NonCanonicalPeltFile(path, NonCanonicalPeltFile.Kind.UNWRITABLE, file, e);
        }

        return Arrays.equals(bytes, canonicalBytes) ? null : new NonCanonicalPeltFile(path, getDifferenceKind(file.getType(), bytes, canonicalBytes), file, null);
    }

    private static NonCanonicalPeltFile.Kind getDifferenceKind(PeltFileType type, byte[] bytes, byte[] canonicalBytes)
    {
        if ((bytes.length > canonicalBytes.length) && Arrays.equals(Arrays.copyOf(bytes, canonicalBytes.length), canonicalBytes))
        {
            return NonCanonicalPeltFile.Kind.TRAILING_BYTES;
        }

        // This does not need to know which versions compress. A payload that is not compressed starts with a string index
        // version, a small 32-bit integer, and no deflate stream starts that way, so it does not inflate.
        int payloadStart = getPayloadStart(type);
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        ByteArrayOutputStream canonicalPayload = new ByteArrayOutputStream();
        int trailingByteCount = inflate(bytes, payloadStart, payload);
        if ((trailingByteCount == -1) ||
                (inflate(canonicalBytes, payloadStart, canonicalPayload) == -1) ||
                !Arrays.equals(payload.toByteArray(), canonicalPayload.toByteArray()))
        {
            return NonCanonicalPeltFile.Kind.DIFFERENT_ENCODING;
        }
        return (trailingByteCount == 0) ? NonCanonicalPeltFile.Kind.DIFFERENT_COMPRESSION : NonCanonicalPeltFile.Kind.TRAILING_BYTES;
    }

    private static int getPayloadStart(PeltFileType type)
    {
        // All files have a signature and a version, and element files also have a reference id version
        int commonHeaderLength = Long.BYTES + Integer.BYTES;
        return (type == PeltFileType.ELEMENT) ? (commonHeaderLength + Integer.BYTES) : commonHeaderLength;
    }

    /**
     * Inflate the raw deflate stream that starts at the given offset.
     *
     * @return number of bytes after the end of the stream, or -1 if there is no complete stream
     */
    private static int inflate(byte[] bytes, int offset, ByteArrayOutputStream output)
    {
        try (CompressorPool.CloseableInflater inflater = CompressorPool.getInstance().borrowInflater(true))
        {
            return inflate(inflater, bytes, offset, output);
        }
        catch (DataFormatException e)
        {
            return -1;
        }
    }

    private static int inflate(Inflater inflater, byte[] bytes, int offset, ByteArrayOutputStream output) throws DataFormatException
    {
        inflater.setInput(bytes, offset, bytes.length - offset);
        byte[] buffer = new byte[8192];
        while (!inflater.finished())
        {
            int count = inflater.inflate(buffer);
            if ((count == 0) && !inflater.finished())
            {
                // the stream needs more input than there is
                return -1;
            }
            output.write(buffer, 0, count);
        }
        return inflater.getRemaining();
    }
}
