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

import org.eclipse.collections.api.factory.Sets;
import org.eclipse.collections.api.set.MutableSet;
import org.eclipse.collections.api.set.SetIterable;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The PELT files of a directory or jar, for tools that work with all of them. PELT files are known by their extensions,
 * and all other files are ignored.
 */
abstract class PeltFileSource implements Closeable
{
    private static final SetIterable<String> FILE_EXTENSIONS = Sets.immutable.with(".pelt", ".pmf", ".psr", ".pxr", ".pbr", ".pfn");

    private PeltFileSource()
    {
    }

    /**
     * Get the paths of the PELT files, relative to the root of the directory or jar, with {@code /} as the separator.
     *
     * @return PELT file paths
     */
    abstract SetIterable<String> getPaths() throws IOException;

    /**
     * Read a file.
     *
     * @param path one of the paths from {@link #getPaths}
     * @return all the bytes of the file
     */
    abstract byte[] read(String path) throws IOException;

    /**
     * Open a directory or jar.
     *
     * @param directoryOrJar directory or jar
     * @return source of its PELT files
     */
    static PeltFileSource open(Path directoryOrJar) throws IOException
    {
        return Files.isDirectory(directoryOrJar) ? new DirectoryFileSource(directoryOrJar) : new JarFileSource(directoryOrJar);
    }

    private static boolean isPeltFile(String path)
    {
        int extensionStart = path.lastIndexOf('.');
        return (extensionStart != -1) && FILE_EXTENSIONS.contains(path.substring(extensionStart));
    }

    private static class DirectoryFileSource extends PeltFileSource
    {
        private final Path directory;

        private DirectoryFileSource(Path directory)
        {
            this.directory = directory;
        }

        @Override
        SetIterable<String> getPaths() throws IOException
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
        byte[] read(String path) throws IOException
        {
            return Files.readAllBytes(this.directory.resolve(path));
        }

        @Override
        public void close()
        {
            // nothing to close
        }
    }

    private static class JarFileSource extends PeltFileSource
    {
        private final ZipFile jar;

        private JarFileSource(Path path) throws IOException
        {
            this.jar = new ZipFile(path.toFile());
        }

        @Override
        SetIterable<String> getPaths()
        {
            MutableSet<String> paths = Sets.mutable.empty();
            this.jar.stream()
                    .filter(entry -> !entry.isDirectory() && isPeltFile(entry.getName()))
                    .forEach(entry -> paths.add(entry.getName()));
            return paths;
        }

        @Override
        byte[] read(String path) throws IOException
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
