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
import org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementDeserializer;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataSerializer;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Locale;
import java.util.Objects;

/**
 * Reads PELT files of any type, going by the signature at the start of the file. This is for tools that work with files
 * as files, such as those that compare builds. Use {@link FileDeserializer} to find and read the file for a particular
 * element or module.
 */
public class PeltFileReader
{
    private static final int COMMON_HEADER_LENGTH = Long.BYTES + Integer.BYTES;

    private final ConcreteElementDeserializer elementDeserializer;
    private final ModuleMetadataSerializer moduleSerializer;

    private PeltFileReader(ConcreteElementDeserializer elementDeserializer, ModuleMetadataSerializer moduleSerializer)
    {
        this.elementDeserializer = elementDeserializer;
        this.moduleSerializer = moduleSerializer;
    }

    /**
     * Read a PELT file. This does not check that the file ends where its content does: like the deserializers, it ignores
     * any bytes after that. {@link PeltFileCanonicalityChecker} finds such files.
     *
     * @param bytes all the bytes of the file
     * @return the file's type, version, and content
     * @throws IllegalArgumentException if the bytes do not start with the header of a PELT file, or if there is no
     *                                  serializer extension for the version in the header
     */
    public PeltFile read(byte[] bytes)
    {
        if (bytes.length < COMMON_HEADER_LENGTH)
        {
            throw new IllegalArgumentException("Not a PELT file: too short to have a header (length " + bytes.length + ")");
        }
        ByteBuffer header = ByteBuffer.wrap(bytes);
        long signature = header.getLong();
        int version = header.getInt();
        PeltFileType type = PeltFileType.fromSignature(signature);
        if (type == null)
        {
            throw new IllegalArgumentException(String.format(Locale.ROOT, "Not a PELT file: unknown signature 0x%016X", signature));
        }
        return new PeltFile(type, version, readContent(type, new ByteArrayInputStream(bytes)));
    }

    private Object readContent(PeltFileType type, InputStream stream)
    {
        switch (type)
        {
            case ELEMENT:
            {
                return this.elementDeserializer.deserialize(stream);
            }
            case MODULE_MANIFEST:
            {
                return this.moduleSerializer.deserializeManifest(stream);
            }
            case MODULE_SOURCE_METADATA:
            {
                return this.moduleSerializer.deserializeSourceMetadata(stream);
            }
            case MODULE_EXTERNAL_REFERENCE_METADATA:
            {
                return this.moduleSerializer.deserializeExternalReferenceMetadata(stream);
            }
            case ELEMENT_BACK_REFERENCE_METADATA:
            {
                return this.moduleSerializer.deserializeBackReferenceMetadata(stream);
            }
            case MODULE_BACK_REFERENCE_INDEX:
            {
                return this.moduleSerializer.deserializeBackReferenceIndex(stream);
            }
            case MODULE_FUNCTION_NAME_METADATA:
            {
                return this.moduleSerializer.deserializeFunctionNameMetadata(stream);
            }
            default:
            {
                throw new IllegalStateException("Unhandled PELT file type: " + type);
            }
        }
    }

    public static Builder builder()
    {
        return new Builder();
    }

    public static class Builder
    {
        private ConcreteElementDeserializer elementDeserializer;
        private ModuleMetadataSerializer moduleSerializer;

        private Builder()
        {
        }

        public Builder withConcreteElementDeserializer(ConcreteElementDeserializer elementDeserializer)
        {
            this.elementDeserializer = elementDeserializer;
            return this;
        }

        public Builder withModuleMetadataSerializer(ModuleMetadataSerializer moduleSerializer)
        {
            this.moduleSerializer = moduleSerializer;
            return this;
        }

        public Builder withSerializers(ConcreteElementDeserializer elementDeserializer, ModuleMetadataSerializer moduleSerializer)
        {
            return withConcreteElementDeserializer(elementDeserializer)
                    .withModuleMetadataSerializer(moduleSerializer);
        }

        public PeltFileReader build()
        {
            Objects.requireNonNull(this.elementDeserializer, "concrete element deserializer is required");
            Objects.requireNonNull(this.moduleSerializer, "module serializer is required");
            return new PeltFileReader(this.elementDeserializer, this.moduleSerializer);
        }
    }
}
