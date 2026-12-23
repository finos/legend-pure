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

import org.eclipse.collections.api.factory.Sets;
import org.eclipse.collections.api.factory.SortedSets;
import org.eclipse.collections.api.set.MutableSet;
import org.eclipse.collections.api.set.SetIterable;
import org.eclipse.collections.api.set.sorted.MutableSortedSet;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Compares the PELT files of two directories or jars, such as those of two builds of the same modules. For files whose
 * bytes differ, it tells whether their content differs or only its encoding, as when different serializer versions wrote
 * them.
 * <p>
 * Files are matched by their paths from the root of the directory or jar, and PELT files are known by their extensions.
 * All other files are ignored. Reference ids are part of the content, so files written with different reference id
 * versions have different content.
 */
public class PeltFileComparer
{
    private static final SetIterable<String> FILE_EXTENSIONS = Sets.immutable.with(".pelt", ".pmf", ".psr", ".pxr", ".pbr", ".pfn");

    private final PeltFileReader reader;

    public PeltFileComparer(PeltFileReader reader)
    {
        this.reader = Objects.requireNonNull(reader, "reader is required");
    }

    /**
     * Compare the PELT files of two directories or jars. Every file that is not the same, byte for byte, on both sides is
     * reported as a difference, in order of path. A difference holds the content of the files that it is about, so for
     * large builds it is best not to collect them all.
     * <p>
     * There are no differences if neither side has a PELT file, so check that the number of files is what it should be
     * before concluding that two builds match.
     *
     * @param first              first directory or jar
     * @param second             second directory or jar
     * @param differenceConsumer consumer of differences
     * @return number of distinct PELT file paths in the two directories or jars
     * @throws UncheckedIOException if there is an error in reading from either directory or jar; a file with bad content
     *                              is not such an error, but is reported as a difference
     */
    public int compare(Path first, Path second, Consumer<? super PeltFileDifference> differenceConsumer)
    {
        try (FileSource firstSource = newFileSource(first);
             FileSource secondSource = newFileSource(second))
        {
            SetIterable<String> firstPaths = firstSource.getPaths();
            SetIterable<String> secondPaths = secondSource.getPaths();
            MutableSortedSet<String> allPaths = SortedSets.mutable.<String>empty().withAll(firstPaths).withAll(secondPaths);
            for (String path : allPaths)
            {
                PeltFileDifference difference = !secondPaths.contains(path) ? PeltFileDifference.onlyInFirst(path) :
                                                !firstPaths.contains(path) ? PeltFileDifference.onlyInSecond(path) :
                                                compareFiles(path, firstSource.read(path), secondSource.read(path));
                if (difference != null)
                {
                    differenceConsumer.accept(difference);
                }
            }
            return allPaths.size();
        }
        catch (IOException e)
        {
            throw new UncheckedIOException("Error comparing " + first + " and " + second + ": " + e.getMessage(), e);
        }
    }

    private PeltFileDifference compareFiles(String path, byte[] firstBytes, byte[] secondBytes)
    {
        if (Arrays.equals(firstBytes, secondBytes))
        {
            return null;
        }

        PeltFile first = null;
        PeltFile second = null;
        RuntimeException firstError = null;
        RuntimeException secondError = null;
        try
        {
            first = this.reader.read(firstBytes);
        }
        catch (RuntimeException e)
        {
            firstError = e;
        }
        try
        {
            second = this.reader.read(secondBytes);
        }
        catch (RuntimeException e)
        {
            secondError = e;
        }
        return ((firstError == null) && (secondError == null)) ?
               PeltFileDifference.differentFiles(path, first, second) :
               PeltFileDifference.unreadable(path, first, second, firstError, secondError);
    }

    private static boolean isPeltFile(String path)
    {
        int extensionStart = path.lastIndexOf('.');
        return (extensionStart != -1) && FILE_EXTENSIONS.contains(path.substring(extensionStart));
    }

    private static FileSource newFileSource(Path path) throws IOException
    {
        return Files.isDirectory(path) ? new DirectoryFileSource(path) : new JarFileSource(path);
    }

    private interface FileSource extends Closeable
    {
        SetIterable<String> getPaths() throws IOException;

        byte[] read(String path) throws IOException;
    }

    private static class DirectoryFileSource implements FileSource
    {
        private final Path directory;

        private DirectoryFileSource(Path directory)
        {
            this.directory = directory;
        }

        @Override
        public SetIterable<String> getPaths() throws IOException
        {
            String separator = this.directory.getFileSystem().getSeparator();
            MutableSet<String> paths = Sets.mutable.empty();
            try (Stream<Path> stream = Files.walk(this.directory))
            {
                stream.filter(file -> isPeltFile(file.toString()) && Files.isRegularFile(file))
                        .forEach(file -> paths.add(this.directory.relativize(file).toString().replace(separator, "/")));
            }
            return paths;
        }

        @Override
        public byte[] read(String path) throws IOException
        {
            return Files.readAllBytes(this.directory.resolve(path));
        }

        @Override
        public void close()
        {
            // nothing to close
        }
    }

    private static class JarFileSource implements FileSource
    {
        private final ZipFile jar;

        private JarFileSource(Path path) throws IOException
        {
            this.jar = new ZipFile(path.toFile());
        }

        @Override
        public SetIterable<String> getPaths()
        {
            MutableSet<String> paths = Sets.mutable.empty();
            this.jar.stream()
                    .filter(entry -> !entry.isDirectory() && isPeltFile(entry.getName()))
                    .forEach(entry -> paths.add(entry.getName()));
            return paths;
        }

        @Override
        public byte[] read(String path) throws IOException
        {
            ZipEntry entry = this.jar.getEntry(path);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream((int) Math.max(0, Math.min(entry.getSize(), 1 << 20)));
            try (InputStream stream = this.jar.getInputStream(entry))
            {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = stream.read(buffer)) != -1)
                {
                    bytes.write(buffer, 0, read);
                }
            }
            return bytes.toByteArray();
        }

        @Override
        public void close() throws IOException
        {
            this.jar.close();
        }
    }
}
