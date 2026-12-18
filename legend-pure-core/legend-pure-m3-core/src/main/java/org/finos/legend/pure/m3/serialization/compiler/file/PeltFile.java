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

import org.finos.legend.pure.m3.serialization.compiler.PeltFileType;

import java.util.Objects;

/**
 * A PELT file that has been read: its type, the version of the serializer extension that wrote it, and its content.
 */
public final class PeltFile
{
    private final PeltFileType type;
    private final int version;
    private final Object content;

    PeltFile(PeltFileType type, int version, Object content)
    {
        this.type = Objects.requireNonNull(type);
        this.version = version;
        this.content = Objects.requireNonNull(content);
    }

    /**
     * Get the type of the file.
     *
     * @return file type
     */
    public PeltFileType getType()
    {
        return this.type;
    }

    /**
     * Get the version of the serializer extension that wrote the file. Element files and module metadata files have
     * separate sequences of versions.
     *
     * @return serializer extension version
     */
    public int getVersion()
    {
        return this.version;
    }

    /**
     * Get the content of the file. Every version that can write the same content gives an equal object here, so files of
     * the same type can be compared by content, whatever versions wrote them. The class depends on the type of the file:
     * <ul>
     *   <li>{@link PeltFileType#ELEMENT}:
     *       {@link org.finos.legend.pure.m3.serialization.compiler.element.SerializableConcreteElement}</li>
     *   <li>{@link PeltFileType#MODULE_MANIFEST}:
     *       {@link org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleManifest}</li>
     *   <li>{@link PeltFileType#MODULE_SOURCE_METADATA}:
     *       {@link org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleSourceMetadata}</li>
     *   <li>{@link PeltFileType#MODULE_EXTERNAL_REFERENCE_METADATA}:
     *       {@link org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleExternalReferenceMetadata}</li>
     *   <li>{@link PeltFileType#ELEMENT_BACK_REFERENCE_METADATA}:
     *       {@link org.finos.legend.pure.m3.serialization.compiler.metadata.ElementBackReferenceMetadata}</li>
     *   <li>{@link PeltFileType#MODULE_BACK_REFERENCE_INDEX}:
     *       {@link org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleBackReferenceIndex}</li>
     *   <li>{@link PeltFileType#MODULE_FUNCTION_NAME_METADATA}:
     *       {@link org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleFunctionNameMetadata}</li>
     * </ul>
     *
     * @return file content
     */
    public Object getContent()
    {
        return this.content;
    }
}
