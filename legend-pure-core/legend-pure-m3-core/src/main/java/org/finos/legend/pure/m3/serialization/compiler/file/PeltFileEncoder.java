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

import org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementSerializer;
import org.finos.legend.pure.m3.serialization.compiler.element.SerializableConcreteElement;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ElementBackReferenceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleBackReferenceIndex;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleExternalReferenceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleFunctionNameMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleManifest;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataSerializer;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleSourceMetadata;

import java.io.ByteArrayOutputStream;

/**
 * Encodes the content of PELT files of every type: the inverse of {@link PeltFileReader}.
 */
class PeltFileEncoder
{
    private final ConcreteElementSerializer elementSerializer;
    private final ModuleMetadataSerializer moduleSerializer;

    PeltFileEncoder(ConcreteElementSerializer elementSerializer, ModuleMetadataSerializer moduleSerializer)
    {
        this.elementSerializer = elementSerializer;
        this.moduleSerializer = moduleSerializer;
    }

    /**
     * Encode the content of a PELT file.
     *
     * @param content content, of one of the classes listed at {@link PeltFile#getContent}
     * @param version element version if the content is an element, and otherwise metadata version
     * @return bytes of the file
     */
    byte[] encode(Object content, int version)
    {
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        if (content instanceof SerializableConcreteElement)
        {
            this.elementSerializer.serialize(stream, (SerializableConcreteElement) content, version);
        }
        else if (content instanceof ModuleManifest)
        {
            this.moduleSerializer.serializeManifest(stream, (ModuleManifest) content, version);
        }
        else if (content instanceof ModuleSourceMetadata)
        {
            this.moduleSerializer.serializeSourceMetadata(stream, (ModuleSourceMetadata) content, version);
        }
        else if (content instanceof ModuleExternalReferenceMetadata)
        {
            this.moduleSerializer.serializeExternalReferenceMetadata(stream, (ModuleExternalReferenceMetadata) content, version);
        }
        else if (content instanceof ElementBackReferenceMetadata)
        {
            this.moduleSerializer.serializeBackReferenceMetadata(stream, (ElementBackReferenceMetadata) content, version);
        }
        else if (content instanceof ModuleBackReferenceIndex)
        {
            this.moduleSerializer.serializeBackReferenceIndex(stream, (ModuleBackReferenceIndex) content, version);
        }
        else if (content instanceof ModuleFunctionNameMetadata)
        {
            this.moduleSerializer.serializeFunctionNameMetadata(stream, (ModuleFunctionNameMetadata) content, version);
        }
        else
        {
            throw new IllegalArgumentException("Not the content of a PELT file: " + content);
        }
        return stream.toByteArray();
    }
}
