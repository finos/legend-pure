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

package org.finos.legend.pure.m3.serialization.compiler.element.v1;

import org.eclipse.collections.api.factory.Sets;
import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.api.set.MutableSet;
import org.finos.legend.pure.m3.serialization.compiler.element.InstanceData;
import org.finos.legend.pure.m3.serialization.compiler.element.PropertyValues;
import org.finos.legend.pure.m3.serialization.compiler.element.Reference;
import org.finos.legend.pure.m3.serialization.compiler.element.SerializableConcreteElement;
import org.finos.legend.pure.m3.serialization.compiler.element.Value;
import org.finos.legend.pure.m3.serialization.compiler.element.ValueOrReferenceVisitor;
import org.finos.legend.pure.m3.serialization.compiler.strings.StringIndexer;
import org.finos.legend.pure.m4.coreinstance.SourceInformation;
import org.finos.legend.pure.m4.coreinstance.compileState.CompileState;
import org.finos.legend.pure.m4.coreinstance.compileState.CompileStateSet;
import org.finos.legend.pure.m4.serialization.Writer;
import org.finos.legend.pure.m4.serialization.binary.BinaryWriters;
import org.finos.legend.pure.m4.serialization.grammar.StringEscape;
import org.finos.legend.pure.m4.tools.NumberTools;
import org.finos.legend.pure.m4.tools.TextTools;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.BigInteger;

class SerializerV1 extends BaseV1
{
    private static final int ALL_COMPILE_STATES = CompileStateSet.toBitSet(CompileState.values());

    private final SerializableConcreteElement element;
    private final StringIndexer stringIndexer;
    private final String sourceId;

    SerializerV1(SerializableConcreteElement element, StringIndexer stringIndexer)
    {
        this.element = element;
        this.stringIndexer = stringIndexer;
        SourceInformation sourceInfo = element.getConcreteElementData().getSourceInformation();
        if (sourceInfo == null)
        {
            throw new IllegalArgumentException(newErrorMessage().append("the element has no source information").toString());
        }
        this.sourceId = sourceInfo.getSourceId();
    }

    void serialize(OutputStream stream)
    {
        // the whole element is checked before any of it is written
        MutableSet<String> strings = new Checker().check();
        try (Writer writer = BinaryWriters.newBinaryWriter(stream, false))
        {
            Writer stringIndexedWriter = this.stringIndexer.writeStringIndex(writer, strings);
            stringIndexedWriter.writeString(this.element.getPath());
            stringIndexedWriter.writeString(this.sourceId);
            serializeInstances(stringIndexedWriter);
        }
    }

    private void serializeInstances(Writer writer)
    {
        int compileStateBitSetWidth = getIntWidth(ALL_COMPILE_STATES);
        writer.writeByte((byte) compileStateBitSetWidth);
        ListIterable<InstanceData> instances = this.element.getInstanceData();
        writer.writeInt(instances.size());
        ValueSerializer valueSerializer = new ValueSerializer(writer, getIntWidth(instances.size()));
        instances.forEach(instance -> serializeInstance(writer, instance, valueSerializer, compileStateBitSetWidth));
    }

    private void serializeInstance(Writer writer, InstanceData instance, ValueSerializer valueSerializer, int compileStateBitSetWidth)
    {
        serializeName(writer, instance.getName());
        writer.writeString(instance.getClassifierPath());
        serializeSourceInfo(writer, instance.getSourceInformation());
        serializeReferenceId(writer, instance.getReferenceId());
        writeIntOfWidth(writer, instance.getCompileStateBitSet(), compileStateBitSetWidth);

        ListIterable<? extends PropertyValues> properties = instance.getPropertyValues();
        writer.writeInt(properties.size());
        properties.forEach(property ->
        {
            writer.writeString(property.getPropertyName());
            writer.writeString(property.getPropertySourceType());
            writer.writeInt(property.getValues().size());
            property.getValues().forEach(value -> value.visit(valueSerializer));
        });
    }

    private void serializeName(Writer writer, String name)
    {
        if (name == null)
        {
            writer.writeBoolean(false);
        }
        else
        {
            writer.writeBoolean(true);
            writer.writeString(name);
        }
    }

    private void serializeSourceInfo(Writer writer, SourceInformation sourceInfo)
    {
        if (sourceInfo == null)
        {
            writer.writeByte((byte) VALUE_NOT_PRESENT);
        }
        else
        {
            int intWidth = getIntWidth(sourceInfo.getStartLine(), sourceInfo.getStartColumn(), sourceInfo.getLine(), sourceInfo.getColumn(), sourceInfo.getEndLine(), sourceInfo.getEndColumn());
            writer.writeByte((byte) (VALUE_PRESENT | intWidth));
            writeIntOfWidth(writer, sourceInfo.getStartLine(), intWidth);
            writeIntOfWidth(writer, sourceInfo.getStartColumn(), intWidth);
            writeIntOfWidth(writer, sourceInfo.getLine(), intWidth);
            writeIntOfWidth(writer, sourceInfo.getColumn(), intWidth);
            writeIntOfWidth(writer, sourceInfo.getEndLine(), intWidth);
            writeIntOfWidth(writer, sourceInfo.getEndColumn(), intWidth);
        }
    }

    private void serializeReferenceId(Writer writer, String referenceId)
    {
        if (referenceId == null)
        {
            writer.writeByte((byte) VALUE_NOT_PRESENT);
        }
        else
        {
            writer.writeByte((byte) VALUE_PRESENT);
            writer.writeString(referenceId);
        }
    }

    private StringBuilder newErrorMessage()
    {
        return StringEscape.escape(new StringBuilder("Cannot serialize "), this.element.getPath()).append(": ");
    }

    /**
     * Checks that this version can hold the element and that the element conforms to the format, and collects the
     * strings to index. A form can come from anywhere, not only from the compiled graph, and what this version cannot
     * hold must be rejected, not dropped or changed.
     */
    private class Checker implements ValueOrReferenceVisitor<Void>
    {
        private final MutableSet<String> strings = Sets.mutable.empty();

        // Where the checker is, for error messages
        private int instanceIndex = -1;
        private String propertyName;

        private MutableSet<String> check()
        {
            addString(SerializerV1.this.element.getPath(), "the path");
            addString(SerializerV1.this.sourceId, "the source id");
            SerializerV1.this.element.getInstanceData().forEachWithIndex((instance, i) ->
            {
                this.instanceIndex = i;
                checkInstance(instance);
            });
            return this.strings;
        }

        private void checkInstance(InstanceData instance)
        {
            if (instance.getName() != null)
            {
                addString(instance.getName(), "the name");
            }
            addString(instance.getClassifierPath(), "the classifier");
            checkSourceInfo(instance);
            if (instance.getReferenceId() != null)
            {
                addString(instance.getReferenceId(), "the reference id");
            }
            if ((instance.getCompileStateBitSet() & ~ALL_COMPILE_STATES) != 0)
            {
                throw newException("unknown compile state in the compile states", "0x" + Integer.toHexString(instance.getCompileStateBitSet()));
            }
            instance.getPropertyValues().forEach(property ->
            {
                this.propertyName = property.getPropertyName();
                addString(property.getPropertyName(), "the name");
                addString(property.getPropertySourceType(), "the source type");
                property.getValues().forEach(value -> value.visit(this));
                this.propertyName = null;
            });
        }

        private void checkSourceInfo(InstanceData instance)
        {
            // This version holds one source id, the element's, and readers give it to every instance with source
            // information
            SourceInformation sourceInfo = instance.getSourceInformation();
            if ((sourceInfo != null) && !SerializerV1.this.sourceId.equals(sourceInfo.getSourceId()))
            {
                throw newException("source id other than the element's, '" + SerializerV1.this.sourceId + "', in the source information", sourceInfo.getMessage());
            }
        }

        @Override
        public Void visit(Reference.InternalReference reference)
        {
            int id = reference.getId();
            if ((id < 0) || (id >= SerializerV1.this.element.getInstanceData().size()))
            {
                throw newException("invalid internal id in a value", Integer.toString(id));
            }
            return null;
        }

        @Override
        public Void visit(Reference.ExternalReference reference)
        {
            addString(reference.getId(), "a value");
            return null;
        }

        @Override
        public Void visit(Value.BooleanValue value)
        {
            return null;
        }

        @Override
        public Void visit(Value.ByteValue value)
        {
            return null;
        }

        @Override
        public Void visit(Value.DateValue value)
        {
            return null;
        }

        @Override
        public Void visit(Value.DateTimeValue value)
        {
            return null;
        }

        @Override
        public Void visit(Value.StrictDateValue value)
        {
            return null;
        }

        @Override
        public Void visit(Value.LatestDateValue value)
        {
            return null;
        }

        @Override
        public Void visit(Value.DecimalValue value)
        {
            // every BigDecimal has a canonical numeral that reads back as the same BigDecimal
            return null;
        }

        @Override
        public Void visit(Value.FloatValue value)
        {
            BigDecimal number = value.getValue();
            if (!number.equals(NumberTools.canonicalizePureFloat(number)))
            {
                throw newException("non-canonical Float in a value", number.toString());
            }
            return null;
        }

        @Override
        public Void visit(Value.IntegerValue value)
        {
            // a canonical Integer is in the smallest type that can hold it, which is the type that readers give it
            Number number = value.getValue();
            if (((number instanceof Long) && (number.intValue() == number.longValue())) ||
                    ((number instanceof BigInteger) && (((BigInteger) number).bitLength() < Long.SIZE)))
            {
                throw newException("non-canonical Integer in a value", number + " in a " + number.getClass().getSimpleName());
            }
            return null;
        }

        @Override
        public Void visit(Value.StrictTimeValue value)
        {
            return null;
        }

        @Override
        public Void visit(Value.StringValue value)
        {
            addString(value.getValue(), "a value");
            return null;
        }

        private void addString(String string, String description)
        {
            // strings are written as UTF-8, which cannot hold an unpaired surrogate
            if (this.strings.add(string) && (TextTools.indexOfUnpairedSurrogate(string) != -1))
            {
                throw newException("unpaired surrogate in " + description, "'" + StringEscape.escape(string) + "'");
            }
        }

        private IllegalArgumentException newException(String problem, String detail)
        {
            StringBuilder builder = newErrorMessage().append(problem);
            if (this.propertyName != null)
            {
                StringEscape.escape(builder.append(" of property '"), this.propertyName).append('\'');
            }
            if (this.instanceIndex != -1)
            {
                builder.append(" of instance ").append(this.instanceIndex);
                StringEscape.escape(builder.append(" ("), SerializerV1.this.element.getInstanceData(this.instanceIndex).getClassifierPath()).append(')');
            }
            return new IllegalArgumentException(builder.append(": ").append(detail).toString());
        }
    }

    // This does not extend ValueOrReferenceConsumer, which would skip a kind of value that has no method here
    private static class ValueSerializer implements ValueOrReferenceVisitor<Void>
    {
        private final Writer writer;
        private final int internalIdWidth;

        private ValueSerializer(Writer writer, int internalIdWidth)
        {
            this.writer = writer;
            this.internalIdWidth = internalIdWidth;
        }

        @Override
        public Void visit(Reference.InternalReference reference)
        {
            this.writer.writeByte((byte) INTERNAL_REFERENCE);
            writeIntOfWidth(this.writer, reference.getId(), this.internalIdWidth);
            return null;
        }

        @Override
        public Void visit(Reference.ExternalReference reference)
        {
            this.writer.writeByte((byte) EXTERNAL_REFERENCE);
            this.writer.writeString(reference.getId());
            return null;
        }

        @Override
        public Void visit(Value.BooleanValue value)
        {
            serializeBoolean(this.writer, value.getValue());
            return null;
        }

        @Override
        public Void visit(Value.ByteValue value)
        {
            serializeByte(this.writer, value.getValue());
            return null;
        }

        @Override
        public Void visit(Value.DateValue value)
        {
            serializeDate(this.writer, value.getValue());
            return null;
        }

        @Override
        public Void visit(Value.DateTimeValue value)
        {
            serializeDateTime(this.writer, value.getValue());
            return null;
        }

        @Override
        public Void visit(Value.StrictDateValue value)
        {
            serializeStrictDate(this.writer, value.getValue());
            return null;
        }

        @Override
        public Void visit(Value.LatestDateValue value)
        {
            serializeLatestDate(this.writer);
            return null;
        }

        @Override
        public Void visit(Value.DecimalValue value)
        {
            serializeDecimal(this.writer, value.getValue());
            return null;
        }

        @Override
        public Void visit(Value.FloatValue value)
        {
            serializeFloat(this.writer, value.getValue());
            return null;
        }

        @Override
        public Void visit(Value.IntegerValue value)
        {
            serializeInteger(this.writer, value.getValue());
            return null;
        }

        @Override
        public Void visit(Value.StrictTimeValue value)
        {
            serializeStrictTime(this.writer, value.getValue());
            return null;
        }

        @Override
        public Void visit(Value.StringValue value)
        {
            serializeString(this.writer, value.getValue());
            return null;
        }
    }
}
