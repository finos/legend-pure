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

import java.util.Objects;

/**
 * A file that {@link PeltFileCanonicalityChecker} has found not to be canonical.
 */
public final class NonCanonicalPeltFile
{
    public enum Kind
    {
        /**
         * The file cannot be read as a PELT file.
         */
        UNREADABLE,

        /**
         * The file can be read, but its version cannot write its content, since the content does not conform to the
         * format. An example is an Integer that was written as if it were too large for 64 bits, but is not.
         */
        UNWRITABLE,

        /**
         * The file has bytes after the end of its content, which readers ignore.
         */
        TRAILING_BYTES,

        /**
         * The file differs from the canonical one only in how it is compressed. Both decompress to the same bytes.
         */
        DIFFERENT_COMPRESSION,

        /**
         * The file encodes its content in some other way than the canonical one, apart from any compression.
         */
        DIFFERENT_ENCODING
    }

    private final String path;
    private final Kind kind;
    private final PeltFile file;
    private final RuntimeException error;

    NonCanonicalPeltFile(String path, Kind kind, PeltFile file, RuntimeException error)
    {
        this.path = Objects.requireNonNull(path);
        this.kind = Objects.requireNonNull(kind);
        this.file = file;
        this.error = error;
    }

    /**
     * Get the path of the file, relative to the root of the directory or jar, with {@code /} as the separator.
     *
     * @return file path
     */
    public String getPath()
    {
        return this.path;
    }

    /**
     * Get the way in which the file is not canonical.
     *
     * @return kind
     */
    public Kind getKind()
    {
        return this.kind;
    }

    /**
     * Get the file as it was read, or null if it is {@link Kind#UNREADABLE}.
     *
     * @return file or null
     */
    public PeltFile getFile()
    {
        return this.file;
    }

    /**
     * Get the error from reading the file, if it is {@link Kind#UNREADABLE}, or from writing its content, if it is
     * {@link Kind#UNWRITABLE}. Otherwise, this is null.
     *
     * @return error or null
     */
    public RuntimeException getError()
    {
        return this.error;
    }

    @Override
    public String toString()
    {
        StringBuilder builder = new StringBuilder(this.path).append(": ");
        switch (this.kind)
        {
            case UNREADABLE:
            {
                return builder.append("unreadable (").append(this.error).append(')').toString();
            }
            case UNWRITABLE:
            {
                return builder.append("content cannot be written (version ").append(this.file.getVersion()).append("; ").append(this.error).append(')').toString();
            }
            case TRAILING_BYTES:
            {
                return appendVersion(builder.append("bytes after the end of the content")).toString();
            }
            case DIFFERENT_COMPRESSION:
            {
                return appendVersion(builder.append("different compression")).toString();
            }
            case DIFFERENT_ENCODING:
            {
                return appendVersion(builder.append("different encoding")).toString();
            }
            default:
            {
                throw new IllegalStateException("Unhandled kind: " + this.kind);
            }
        }
    }

    private StringBuilder appendVersion(StringBuilder builder)
    {
        return builder.append(" (version ").append(this.file.getVersion()).append(')');
    }
}
