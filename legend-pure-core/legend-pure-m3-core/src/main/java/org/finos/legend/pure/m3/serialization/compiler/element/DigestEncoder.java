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

package org.finos.legend.pure.m3.serialization.compiler.element;

import org.eclipse.collections.api.list.ListIterable;
import org.finos.legend.pure.m4.coreinstance.SourceInformation;
import org.finos.legend.pure.m4.coreinstance.primitive.date.PureDate;
import org.finos.legend.pure.m4.coreinstance.primitive.strictTime.PureStrictTime;
import org.finos.legend.pure.m4.serialization.Writer;
import org.finos.legend.pure.m4.serialization.grammar.StringEscape;
import org.finos.legend.pure.m4.tools.NumberTools;
import org.finos.legend.pure.m4.tools.TextTools;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

/**
 * Writes the digest encoding of a concrete element's serializable form: bytes that exist only to be hashed, and are
 * never written to a file. Two forms have the same encoding exactly when they have the same content.
 * <p>
 * The element, each of its instances, and each of their properties are written as records. A record is a sequence of
 * fields, each a tag and then its content, in ascending order of tag, and then a zero byte. A field that is absent is
 * left out. Each value is written as a tag for its kind and then its content. Integers are big-endian, a string is the
 * number of its UTF-8 bytes and then the bytes, and a list is the number of its items and then the items. Numbers are
 * written as their canonical numerals, so the encoding does not depend on the Java types that hold them.
 * <p>
 * The encoding is frozen, since digests may be stored. It can grow only in ways that leave existing encodings as they
 * are: a new attribute takes a new field tag and is left out when absent, and a new kind of value takes a new value
 * tag. Any other change needs a new digest prefix.
 */
final class DigestEncoder
{
    private static final int END_OF_RECORD = 0;

    // Fields of an element
    private static final int ELEMENT_PATH = 1;
    private static final int ELEMENT_REFERENCE_ID_VERSION = 2;
    private static final int ELEMENT_INSTANCES = 3;

    // Fields of an instance
    private static final int INSTANCE_NAME = 1;
    private static final int INSTANCE_CLASSIFIER = 2;
    private static final int INSTANCE_SOURCE_INFORMATION = 3;
    private static final int INSTANCE_REFERENCE_ID = 4;
    private static final int INSTANCE_COMPILE_STATES = 5;
    private static final int INSTANCE_PROPERTIES = 6;

    // Fields of a property
    private static final int PROPERTY_NAME = 1;
    private static final int PROPERTY_SOURCE_TYPE = 2;
    private static final int PROPERTY_VALUES = 3;

    // Kinds of values
    private static final int INTERNAL_REFERENCE = 1;
    private static final int EXTERNAL_REFERENCE = 2;
    private static final int BOOLEAN = 3;
    private static final int BYTE = 4;
    private static final int DATE = 5;
    private static final int STRICT_DATE = 6;
    private static final int DATE_TIME = 7;
    private static final int LATEST_DATE = 8;
    private static final int INTEGER = 9;
    private static final int FLOAT = 10;
    private static final int DECIMAL = 11;
    private static final int STRICT_TIME = 12;
    private static final int STRING = 13;

    // The last part present in a date or time
    private static final int YEAR = 0;
    private static final int MONTH = 1;
    private static final int DAY = 2;
    private static final int HOUR = 3;
    private static final int MINUTE = 4;
    private static final int SECOND = 5;
    private static final int SUBSECOND = 6;

    private final Writer writer;
    private final SerializableConcreteElement element;
    private final boolean includeSourceInformation;
    private final ValueOrReferenceVisitor<Void> valueWriter = new ValueWriter();

    // Where the encoder is, for error messages
    private int instanceIndex = -1;
    private String propertyName;

    private DigestEncoder(Writer writer, SerializableConcreteElement element, boolean includeSourceInformation)
    {
        this.writer = writer;
        this.element = element;
        this.includeSourceInformation = includeSourceInformation;
    }

    /**
     * Write the digest encoding of a concrete element's serializable form.
     *
     * @param writer  writer
     * @param element serializable form of the element
     * @throws IllegalArgumentException if the form holds a Float that is not canonical or a string that is not
     *                                  well-formed
     */
    static void encode(Writer writer, SerializableConcreteElement element)
    {
        new DigestEncoder(writer, element, true).writeElement();
    }

    /**
     * Write the digest encoding of a concrete element's serializable form as if none of its instances had source
     * information. Two forms have the same encoding exactly when they have the same content apart from that.
     *
     * @param writer  writer
     * @param element serializable form of the element
     * @throws IllegalArgumentException if the form holds a Float that is not canonical or, outside its source
     *                                  information, a string that is not well-formed
     */
    static void encodeWithoutSourceInformation(Writer writer, SerializableConcreteElement element)
    {
        new DigestEncoder(writer, element, false).writeElement();
    }

    /**
     * Write a string as the digest encoding does, for digests of more than one element.
     *
     * @param writer writer
     * @param string well-formed string
     */
    static void encodeString(Writer writer, String string)
    {
        byte[] bytes = string.getBytes(StandardCharsets.UTF_8);
        writer.writeInt(bytes.length);
        writer.writeBytes(bytes);
    }

    private void writeElement()
    {
        writeTag(ELEMENT_PATH);
        writeString(this.element.getPath(), "the path");

        writeTag(ELEMENT_REFERENCE_ID_VERSION);
        this.writer.writeInt(this.element.getReferenceIdVersion());

        writeTag(ELEMENT_INSTANCES);
        ListIterable<InstanceData> instances = this.element.getInstanceData();
        this.writer.writeInt(instances.size());
        instances.forEachWithIndex((instance, i) ->
        {
            this.instanceIndex = i;
            writeInstance(instance);
        });

        writeTag(END_OF_RECORD);
    }

    private void writeInstance(InstanceData instance)
    {
        if (instance.getName() != null)
        {
            writeTag(INSTANCE_NAME);
            writeString(instance.getName(), "the name");
        }

        writeTag(INSTANCE_CLASSIFIER);
        writeString(instance.getClassifierPath(), "the classifier");

        SourceInformation sourceInfo = this.includeSourceInformation ? instance.getSourceInformation() : null;
        if (sourceInfo != null)
        {
            writeTag(INSTANCE_SOURCE_INFORMATION);
            writeString(sourceInfo.getSourceId(), "the source id");
            this.writer.writeInt(sourceInfo.getStartLine());
            this.writer.writeInt(sourceInfo.getStartColumn());
            this.writer.writeInt(sourceInfo.getLine());
            this.writer.writeInt(sourceInfo.getColumn());
            this.writer.writeInt(sourceInfo.getEndLine());
            this.writer.writeInt(sourceInfo.getEndColumn());
        }

        if (instance.getReferenceId() != null)
        {
            writeTag(INSTANCE_REFERENCE_ID);
            writeString(instance.getReferenceId(), "the reference id");
        }

        writeTag(INSTANCE_COMPILE_STATES);
        this.writer.writeInt(instance.getCompileStateBitSet());

        writeTag(INSTANCE_PROPERTIES);
        this.writer.writeInt(instance.getPropertyValues().size());
        instance.getPropertyValues().forEach(this::writeProperty);

        writeTag(END_OF_RECORD);
    }

    private void writeProperty(PropertyValues propertyValues)
    {
        this.propertyName = propertyValues.getPropertyName();

        writeTag(PROPERTY_NAME);
        writeString(propertyValues.getPropertyName(), "the name");

        writeTag(PROPERTY_SOURCE_TYPE);
        writeString(propertyValues.getPropertySourceType(), "the source type");

        writeTag(PROPERTY_VALUES);
        this.writer.writeInt(propertyValues.getValues().size());
        propertyValues.getValues().forEach(value -> value.visit(this.valueWriter));

        writeTag(END_OF_RECORD);
        this.propertyName = null;
    }

    private void writeDate(PureDate date)
    {
        this.writer.writeInt(date.getYear());
        writeByte(getLastPart(date));
        if (date.hasMonth())
        {
            writeByte(date.getMonth());
            if (date.hasDay())
            {
                writeByte(date.getDay());
                if (date.hasHour())
                {
                    writeByte(date.getHour());
                    if (date.hasMinute())
                    {
                        writeByte(date.getMinute());
                        if (date.hasSecond())
                        {
                            writeByte(date.getSecond());
                            if (date.hasSubsecond())
                            {
                                writeValueString(date.getSubsecond());
                            }
                        }
                    }
                }
            }
        }
    }

    private static int getLastPart(PureDate date)
    {
        return !date.hasMonth() ? YEAR :
               !date.hasDay() ? MONTH :
               !date.hasHour() ? DAY :
               !date.hasMinute() ? HOUR :
               !date.hasSecond() ? MINUTE :
               !date.hasSubsecond() ? SECOND : SUBSECOND;
    }

    private void writeStrictTime(PureStrictTime time)
    {
        // a strict time always has a minute
        writeByte(!time.hasSecond() ? MINUTE : !time.hasSubsecond() ? SECOND : SUBSECOND);
        writeByte(time.getHour());
        writeByte(time.getMinute());
        if (time.hasSecond())
        {
            writeByte(time.getSecond());
            if (time.hasSubsecond())
            {
                writeValueString(time.getSubsecond());
            }
        }
    }

    private void writeFloat(BigDecimal value)
    {
        // The compiler makes Floats canonical, so one that is not canonical is a mistake in whatever made the form
        if (!value.equals(NumberTools.canonicalizePureFloat(value)))
        {
            throw new IllegalArgumentException(appendLocation(newErrorMessage().append("non-canonical Float in a value")).append(": ").append(value).toString());
        }
        writeValueString(value.toPlainString());
    }

    private void writeTag(int tag)
    {
        writeByte(tag);
    }

    private void writeByte(int b)
    {
        this.writer.writeByte((byte) b);
    }

    private void writeValueString(String string)
    {
        writeString(string, "a value");
    }

    private void writeString(String string, String description)
    {
        // an unpaired surrogate has no UTF-8 encoding, so different strings would be written as the same bytes
        if (TextTools.indexOfUnpairedSurrogate(string) != -1)
        {
            StringBuilder builder = appendLocation(newErrorMessage().append("unpaired surrogate in ").append(description));
            throw new IllegalArgumentException(StringEscape.escape(builder.append(": '"), string).append('\'').toString());
        }
        encodeString(this.writer, string);
    }

    private StringBuilder newErrorMessage()
    {
        return StringEscape.escape(new StringBuilder("Cannot compute a digest of "), this.element.getPath()).append(": ");
    }

    private StringBuilder appendLocation(StringBuilder builder)
    {
        if (this.propertyName != null)
        {
            StringEscape.escape(builder.append(" of property '"), this.propertyName).append('\'');
        }
        if (this.instanceIndex != -1)
        {
            builder.append(" of instance ").append(this.instanceIndex);
        }
        return builder;
    }

    // This does not extend ValueOrReferenceConsumer, which would skip a kind of value that has no method here
    private class ValueWriter implements ValueOrReferenceVisitor<Void>
    {
        @Override
        public Void visit(Reference.InternalReference reference)
        {
            writeTag(INTERNAL_REFERENCE);
            DigestEncoder.this.writer.writeInt(reference.getId());
            return null;
        }

        @Override
        public Void visit(Reference.ExternalReference reference)
        {
            writeTag(EXTERNAL_REFERENCE);
            writeValueString(reference.getId());
            return null;
        }

        @Override
        public Void visit(Value.BooleanValue value)
        {
            writeTag(BOOLEAN);
            writeByte(value.getValue() ? 1 : 0);
            return null;
        }

        @Override
        public Void visit(Value.ByteValue value)
        {
            writeTag(BYTE);
            writeByte(value.getValue());
            return null;
        }

        @Override
        public Void visit(Value.DateValue value)
        {
            writeTag(DATE);
            writeDate(value.getValue());
            return null;
        }

        @Override
        public Void visit(Value.StrictDateValue value)
        {
            writeTag(STRICT_DATE);
            writeDate(value.getValue());
            return null;
        }

        @Override
        public Void visit(Value.DateTimeValue value)
        {
            writeTag(DATE_TIME);
            writeDate(value.getValue());
            return null;
        }

        @Override
        public Void visit(Value.LatestDateValue value)
        {
            writeTag(LATEST_DATE);
            return null;
        }

        @Override
        public Void visit(Value.IntegerValue value)
        {
            writeTag(INTEGER);
            writeValueString(value.getValue().toString());
            return null;
        }

        @Override
        public Void visit(Value.FloatValue value)
        {
            writeTag(FLOAT);
            writeFloat(value.getValue());
            return null;
        }

        @Override
        public Void visit(Value.DecimalValue value)
        {
            writeTag(DECIMAL);
            writeValueString(NumberTools.toCanonicalPureDecimal(value.getValue()));
            return null;
        }

        @Override
        public Void visit(Value.StrictTimeValue value)
        {
            writeTag(STRICT_TIME);
            writeStrictTime(value.getValue());
            return null;
        }

        @Override
        public Void visit(Value.StringValue value)
        {
            writeTag(STRING);
            writeValueString(value.getValue());
            return null;
        }
    }
}
