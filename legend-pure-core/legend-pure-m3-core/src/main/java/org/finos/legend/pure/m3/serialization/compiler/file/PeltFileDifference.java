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

import java.util.Objects;

/**
 * A difference that {@link PeltFileComparer} has found between the PELT files of two directories or jars.
 */
public final class PeltFileDifference
{
    public enum Kind
    {
        /**
         * The file is only in the first directory or jar.
         */
        ONLY_IN_FIRST,

        /**
         * The file is only in the second directory or jar.
         */
        ONLY_IN_SECOND,

        /**
         * The files have different content. For element files, and for the back reference metadata of elements,
         * {@link org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementComparer} finds where it differs.
         */
        DIFFERENT_CONTENT,

        /**
         * The files have the same content, but their bytes differ.
         */
        DIFFERENT_ENCODING,

        /**
         * The bytes of the files differ, and at least one of them cannot be read as a PELT file.
         */
        UNREADABLE
    }

    private final String path;
    private final Kind kind;
    private final PeltFile first;
    private final PeltFile second;
    private final RuntimeException firstError;
    private final RuntimeException secondError;

    private PeltFileDifference(String path, Kind kind, PeltFile first, PeltFile second, RuntimeException firstError, RuntimeException secondError)
    {
        this.path = Objects.requireNonNull(path);
        this.kind = kind;
        this.first = first;
        this.second = second;
        this.firstError = firstError;
        this.secondError = secondError;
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
     * Get the kind of difference.
     *
     * @return kind of difference
     */
    public Kind getKind()
    {
        return this.kind;
    }

    /**
     * Get the file from the first directory or jar. This is null if the file is on one side only, or if this side's file
     * cannot be read.
     *
     * @return first file or null
     */
    public PeltFile getFirst()
    {
        return this.first;
    }

    /**
     * Get the file from the second directory or jar. This is null if the file is on one side only, or if this side's
     * file cannot be read.
     *
     * @return second file or null
     */
    public PeltFile getSecond()
    {
        return this.second;
    }

    /**
     * Get the error from reading the first file, or null if there was none.
     *
     * @return error from the first file or null
     */
    public RuntimeException getFirstError()
    {
        return this.firstError;
    }

    /**
     * Get the error from reading the second file, or null if there was none.
     *
     * @return error from the second file or null
     */
    public RuntimeException getSecondError()
    {
        return this.secondError;
    }

    @Override
    public String toString()
    {
        StringBuilder builder = new StringBuilder(this.path).append(": ");
        switch (this.kind)
        {
            case ONLY_IN_FIRST:
            {
                return builder.append("only in first").toString();
            }
            case ONLY_IN_SECOND:
            {
                return builder.append("only in second").toString();
            }
            case DIFFERENT_CONTENT:
            {
                return appendVersions(builder.append("different content")).toString();
            }
            case DIFFERENT_ENCODING:
            {
                return appendVersions(builder.append("same content, different encoding")).toString();
            }
            case UNREADABLE:
            {
                builder.append("unreadable (");
                if (this.firstError != null)
                {
                    builder.append("first: ").append(this.firstError);
                }
                if (this.secondError != null)
                {
                    builder.append((this.firstError == null) ? "second: " : "; second: ").append(this.secondError);
                }
                return builder.append(')').toString();
            }
            default:
            {
                throw new IllegalStateException("Unhandled kind: " + this.kind);
            }
        }
    }

    private StringBuilder appendVersions(StringBuilder builder)
    {
        return (this.first.getVersion() == this.second.getVersion()) ?
               builder.append(" (both version ").append(this.first.getVersion()).append(')') :
               builder.append(" (first version ").append(this.first.getVersion()).append(", second version ").append(this.second.getVersion()).append(')');
    }

    static PeltFileDifference onlyInFirst(String path)
    {
        return new PeltFileDifference(path, Kind.ONLY_IN_FIRST, null, null, null, null);
    }

    static PeltFileDifference onlyInSecond(String path)
    {
        return new PeltFileDifference(path, Kind.ONLY_IN_SECOND, null, null, null, null);
    }

    static PeltFileDifference differentFiles(String path, PeltFile first, PeltFile second)
    {
        Kind kind = first.getContent().equals(second.getContent()) ? Kind.DIFFERENT_ENCODING : Kind.DIFFERENT_CONTENT;
        return new PeltFileDifference(path, kind, first, second, null, null);
    }

    static PeltFileDifference unreadable(String path, PeltFile first, PeltFile second, RuntimeException firstError, RuntimeException secondError)
    {
        return new PeltFileDifference(path, Kind.UNREADABLE, first, second, firstError, secondError);
    }
}
