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

package org.finos.legend.pure.m3.serialization.compiler.element.v2;

import org.finos.legend.pure.m3.navigation.ProcessorSupport;
import org.finos.legend.pure.m3.serialization.compiler.CanonicalDeflater;
import org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementSerializerExtension;
import org.finos.legend.pure.m3.serialization.compiler.element.DeserializedConcreteElement;
import org.finos.legend.pure.m3.serialization.compiler.element.v1.ConcreteElementSerializerV1;
import org.finos.legend.pure.m3.serialization.compiler.reference.ReferenceIdProvider;
import org.finos.legend.pure.m3.serialization.compiler.strings.StringIndexer;
import org.finos.legend.pure.m3.tools.CompressorPool;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.util.zip.InflaterInputStream;

public class ConcreteElementSerializerV2 implements ConcreteElementSerializerExtension
{
    private final ConcreteElementSerializerV1 v1 = new ConcreteElementSerializerV1();

    @Override
    public int version()
    {
        return 2;
    }

    @Override
    public void serialize(OutputStream stream, CoreInstance element, StringIndexer stringIndexer, ReferenceIdProvider referenceIdProvider, ProcessorSupport processorSupport)
    {
        // The canonical encoder compresses the whole V1 payload at once, and its output depends on that payload alone,
        // so the file has the same bytes wherever it is written
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        this.v1.serialize(payload, element, stringIndexer, referenceIdProvider, processorSupport);
        try
        {
            stream.write(CanonicalDeflater.deflate(payload.toByteArray()));
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public DeserializedConcreteElement deserialize(InputStream stream, StringIndexer stringIndexer, int referenceIdVersion)
    {
        try (CompressorPool.CloseableInflater inflater = CompressorPool.getInstance().borrowInflater(true))
        {
            // V1 reads a primitive at a time: the buffer saves a call to the inflater for each one
            return this.v1.deserialize(new BufferedInputStream(new InflaterInputStream(stream, inflater)), stringIndexer, referenceIdVersion);
        }
    }
}
