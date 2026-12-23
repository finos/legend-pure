// Copyright 2025 Goldman Sachs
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

package org.finos.legend.pure.m3.serialization.compiler.element;

import org.finos.legend.pure.m3.navigation.ProcessorSupport;
import org.finos.legend.pure.m3.serialization.compiler.SerializerExtension;
import org.finos.legend.pure.m3.serialization.compiler.reference.ReferenceIdProvider;
import org.finos.legend.pure.m3.serialization.compiler.strings.StringIndexer;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;

import java.io.InputStream;
import java.io.OutputStream;

public interface ConcreteElementSerializerExtension extends SerializerExtension
{
    /**
     * Serialize a concrete element. This is retained temporarily for backward compatibility. It generates the element's
     * serializable form with {@link SerializableConcreteElementGenerator}, and serializes that.
     *
     * @param stream              stream to write to
     * @param element             concrete element
     * @param stringIndexer       string indexer
     * @param referenceIdProvider reference id provider
     * @param processorSupport    processor support
     * @deprecated generate the serializable form, and use {@link #serialize(OutputStream, SerializableConcreteElement, StringIndexer)}
     */
    @Deprecated
    default void serialize(OutputStream stream, CoreInstance element, StringIndexer stringIndexer, ReferenceIdProvider referenceIdProvider, ProcessorSupport processorSupport)
    {
        serialize(stream, SerializableConcreteElementGenerator.generate(element, referenceIdProvider, processorSupport), stringIndexer);
    }

    /**
     * Serialize the serializable form of a concrete element. What is written depends on nothing but the form and the
     * string indexer's default version, and {@link #deserialize} gives back an equal form. This does not write the
     * form's reference id version, which must be given to {@link #deserialize}.
     *
     * @param stream        stream to write to
     * @param element       serializable form of the element
     * @param stringIndexer string indexer
     * @throws IllegalArgumentException if this version cannot hold the form, or the form does not conform to the format
     */
    void serialize(OutputStream stream, SerializableConcreteElement element, StringIndexer stringIndexer);

    SerializableConcreteElement deserialize(InputStream stream, StringIndexer stringIndexer, int referenceIdVersion);
}
