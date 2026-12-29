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

import org.eclipse.collections.api.list.ListIterable;
import org.finos.legend.pure.m3.serialization.compiler.element.InstanceData;
import org.finos.legend.pure.m3.serialization.compiler.element.PropertyValues;
import org.finos.legend.pure.m3.serialization.compiler.element.Reference;
import org.finos.legend.pure.m3.serialization.compiler.element.SerializableConcreteElement;
import org.finos.legend.pure.m3.serialization.compiler.element.Value;
import org.finos.legend.pure.m3.serialization.compiler.element.ValueOrReferenceVisitor;
import org.finos.legend.pure.m3.serialization.compiler.metadata.BackReference;
import org.finos.legend.pure.m3.serialization.compiler.metadata.BackReferenceVisitor;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ConcreteElementMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ElementBackReferenceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ElementExternalReferenceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.FunctionsByName;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleBackReferenceIndex;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleExternalReferenceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleFunctionNameMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleManifest;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleSourceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.SourceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.SourceSectionMetadata;
import org.finos.legend.pure.m4.coreinstance.SourceInformation;
import org.finos.legend.pure.m4.coreinstance.compileState.CompileState;
import org.finos.legend.pure.m4.coreinstance.compileState.CompileStateSet;
import org.finos.legend.pure.m4.coreinstance.primitive.date.PureDate;
import org.finos.legend.pure.m4.coreinstance.primitive.strictTime.PureStrictTime;
import org.finos.legend.pure.m4.serialization.grammar.StringEscape;
import org.finos.legend.pure.m4.tools.NumberTools;
import org.finos.legend.pure.m4.tools.TextTools;

import java.math.BigDecimal;
import java.util.function.Consumer;

/**
 * Writes the content of a PELT file as text: JSON that people can read and compare, and that any language can parse. It
 * holds everything in the content, and {@link PeltTextReader} reads it back.
 * <p>
 * The text depends on nothing but the content, so it is the same whatever serializer extension versions wrote the file.
 * It has one fixed layout, so equal content has equal text. All of its characters are ASCII, and every line ends with a
 * line feed, on every platform. Integers, Floats, and Decimals are strings that hold their canonical numerals, since
 * many JSON parsers read numbers as doubles.
 */
public final class PeltTextWriter
{
    private static final int ALL_COMPILE_STATES = CompileStateSet.toBitSet(CompileState.values());

    private static final char[] HEX_DIGITS = "0123456789abcdef".toCharArray();

    private final StringBuilder builder = new StringBuilder();
    private final ValueOrReferenceVisitor<Void> valueWriter = new ValueWriter();
    private final BackReferenceVisitor<Void> backReferenceWriter = new BackReferenceWriter();

    // The layout: how far the current line is indented, and whether the innermost object has a member yet
    private int indentation = 0;
    private boolean hasMember = false;

    // What is being written and where the writer is, for error messages
    private final PeltTextLocation location = new PeltTextLocation();
    private String name;

    // The number of instances in the element, if the content is an element
    private int instanceCount;

    private PeltTextWriter()
    {
    }

    /**
     * Write the content of a PELT file as text.
     *
     * @param content content of a PELT file, of any of the classes listed at {@link PeltFile#getContent}
     * @return text
     * @throws IllegalArgumentException if the content is of another class, or if it holds something that no PELT file
     *                                  can: a string that is not well-formed, a Float that is not canonical, an unknown
     *                                  compile state, or a reference to an instance that the element does not have
     */
    public static String write(Object content)
    {
        PeltTextWriter writer = new PeltTextWriter();
        writer.writeContent(content);
        return writer.builder.append('\n').toString();
    }

    private void writeContent(Object content)
    {
        if (content instanceof SerializableConcreteElement)
        {
            writeElement((SerializableConcreteElement) content);
        }
        else if (content instanceof ModuleManifest)
        {
            writeManifest((ModuleManifest) content);
        }
        else if (content instanceof ModuleSourceMetadata)
        {
            writeSourceMetadata((ModuleSourceMetadata) content);
        }
        else if (content instanceof ModuleExternalReferenceMetadata)
        {
            writeExternalReferenceMetadata((ModuleExternalReferenceMetadata) content);
        }
        else if (content instanceof ElementBackReferenceMetadata)
        {
            writeElementBackReferenceMetadata((ElementBackReferenceMetadata) content);
        }
        else if (content instanceof ModuleBackReferenceIndex)
        {
            writeBackReferenceIndex((ModuleBackReferenceIndex) content);
        }
        else if (content instanceof ModuleFunctionNameMetadata)
        {
            writeFunctionNameMetadata((ModuleFunctionNameMetadata) content);
        }
        else
        {
            throw new IllegalArgumentException("Not the content of a PELT file: " + ((content == null) ? null : content.getClass().getName()));
        }
    }

    // Elements

    private void writeElement(SerializableConcreteElement element)
    {
        this.name = element.getPath();
        this.instanceCount = element.getInstanceData().size();
        writeObject(() ->
        {
            writeMember("kind", "element");
            writeMember("path", element.getPath());
            writeMember("referenceIdVersion", element.getReferenceIdVersion());
            writeMember("instances", element.getInstanceData(), this::writeInstance);
        });
    }

    private void writeInstance(InstanceData instance)
    {
        writeObject(() ->
        {
            if (instance.getName() != null)
            {
                writeMember("name", instance.getName());
            }
            writeMember("classifier", instance.getClassifierPath());
            if (instance.getSourceInformation() != null)
            {
                writeMember("sourceInformation", instance.getSourceInformation());
            }
            if (instance.getReferenceId() != null)
            {
                writeMember("referenceId", instance.getReferenceId());
            }
            writeMember("compileStates", () -> writeCompileStates(instance.getCompileStateBitSet()));
            writeMember("properties", instance.getPropertyValues(), this::writeProperty);
        });
    }

    private void writeCompileStates(int compileStates)
    {
        if ((compileStates & ~ALL_COMPILE_STATES) != 0)
        {
            throw newException("unknown compile state", "0x" + Integer.toHexString(compileStates));
        }
        this.builder.append('[');
        String separator = "";
        for (CompileState state : CompileStateSet.fromBitSet(compileStates))
        {
            this.builder.append(separator).append('"').append(state.name()).append('"');
            separator = ", ";
        }
        this.builder.append(']');
    }

    private void writeProperty(PropertyValues property)
    {
        writeObject(() ->
        {
            writeMember("name", property.getPropertyName());
            writeMember("sourceType", property.getPropertySourceType());
            writeMember("values", property.getValues(), value -> value.visit(this.valueWriter));
        });
    }

    // Module metadata

    private void writeManifest(ModuleManifest manifest)
    {
        this.name = manifest.getModuleName();
        writeObject(() ->
        {
            writeMember("kind", "manifest");
            writeMember("module", manifest.getModuleName());
            writeMember("dependencies", manifest.getDependencies(), this::writeString);
            writeMember("elements", manifest.getElements(), this::writeElementMetadata);
        });
    }

    private void writeElementMetadata(ConcreteElementMetadata element)
    {
        writeObject(() ->
        {
            writeMember("path", element.getPath());
            writeMember("classifier", element.getClassifierPath());
            writeMember("sourceInformation", element.getSourceInformation());
        });
    }

    private void writeSourceMetadata(ModuleSourceMetadata metadata)
    {
        this.name = metadata.getModuleName();
        writeObject(() ->
        {
            writeMember("kind", "sourceMetadata");
            writeMember("module", metadata.getModuleName());
            writeMember("sources", metadata.getSources(), this::writeSource);
        });
    }

    private void writeSource(SourceMetadata source)
    {
        writeObject(() ->
        {
            writeMember("sourceId", source.getSourceId());
            writeMember("sections", source.getSections(), this::writeSection);
        });
    }

    private void writeSection(SourceSectionMetadata section)
    {
        writeObject(() ->
        {
            writeMember("parser", section.getParser());
            writeMember("elements", section.getElements(), this::writeString);
        });
    }

    private void writeExternalReferenceMetadata(ModuleExternalReferenceMetadata metadata)
    {
        this.name = metadata.getModuleName();
        writeObject(() ->
        {
            writeMember("kind", "externalReferences");
            writeMember("module", metadata.getModuleName());
            writeMember("referenceIdVersion", metadata.getReferenceIdVersion());
            writeMember("elements", metadata.getExternalReferences(), this::writeElementExternalReferences);
        });
    }

    private void writeElementExternalReferences(ElementExternalReferenceMetadata element)
    {
        writeObject(() ->
        {
            writeMember("path", element.getElementPath());
            writeMember("references", element.getExternalReferences(), this::writeString);
        });
    }

    private void writeElementBackReferenceMetadata(ElementBackReferenceMetadata metadata)
    {
        this.name = metadata.getElementPath();
        writeObject(() ->
        {
            writeMember("kind", "elementBackReferences");
            writeMember("path", metadata.getElementPath());
            writeMember("referenceIdVersion", metadata.getReferenceIdVersion());
            writeMember("instances", metadata.getInstanceBackReferenceMetadata(), this::writeInstanceBackReferences);
        });
    }

    private void writeInstanceBackReferences(ElementBackReferenceMetadata.InstanceBackReferenceMetadata instance)
    {
        writeObject(() ->
        {
            writeMember("referenceId", instance.getInstanceReferenceId());
            writeMember("backReferences", instance.getBackReferences(), backReference -> backReference.visit(this.backReferenceWriter));
        });
    }

    private void writeBackReferenceIndex(ModuleBackReferenceIndex index)
    {
        this.name = index.getModuleName();
        writeObject(() ->
        {
            writeMember("kind", "backReferenceIndex");
            writeMember("module", index.getModuleName());
            writeMember("elements", index.getElementPaths(), this::writeString);
        });
    }

    private void writeFunctionNameMetadata(ModuleFunctionNameMetadata metadata)
    {
        this.name = metadata.getModuleName();
        writeObject(() ->
        {
            writeMember("kind", "functionNames");
            writeMember("module", metadata.getModuleName());
            writeMember("functionNames", metadata.getFunctionsByName(), this::writeFunctionsByName);
        });
    }

    private void writeFunctionsByName(FunctionsByName functions)
    {
        writeObject(() ->
        {
            writeMember("name", functions.getFunctionName());
            writeMember("functions", functions.getFunctions(), this::writeString);
        });
    }

    // Objects and arrays, laid out with each member or item on lines of its own

    private void writeObject(Runnable memberWriter)
    {
        this.builder.append('{');
        this.indentation++;
        this.hasMember = false;
        memberWriter.run();
        // No object is empty, so the object around this one, if any, has a member as well: the one that holds this one
        this.indentation--;
        startLine();
        this.builder.append('}');
    }

    private void writeMember(String key, String string)
    {
        writeMember(key, () -> writeString(string));
    }

    private void writeMember(String key, int number)
    {
        writeMember(key, () -> this.builder.append(number));
    }

    private void writeMember(String key, SourceInformation sourceInfo)
    {
        writeMember(key, () -> writeSourceInformation(sourceInfo));
    }

    private <T> void writeMember(String key, ListIterable<T> items, Consumer<? super T> itemWriter)
    {
        writeMember(key, () -> writeArray(items, itemWriter));
    }

    private void writeMember(String key, Runnable valueWriter)
    {
        if (this.hasMember)
        {
            this.builder.append(',');
        }
        this.hasMember = true;
        startLine();
        writeKeyAndValue(key, valueWriter);
    }

    private <T> void writeArray(ListIterable<T> items, Consumer<? super T> itemWriter)
    {
        this.builder.append('[');
        if (items.notEmpty())
        {
            this.indentation++;
            items.forEachWithIndex((item, i) ->
            {
                if (i > 0)
                {
                    this.builder.append(',');
                }
                startLine();
                this.location.enterIndex(i);
                itemWriter.accept(item);
                this.location.leave();
            });
            this.indentation--;
            startLine();
        }
        this.builder.append(']');
    }

    private void startLine()
    {
        this.builder.append('\n');
        for (int i = 0; i < this.indentation; i++)
        {
            this.builder.append("  ");
        }
    }

    // What the layout puts on one line

    private void writeKeyAndValue(String key, Runnable valueWriter)
    {
        this.builder.append('"').append(key).append("\": ");
        this.location.enterKey(key);
        valueWriter.run();
        this.location.leave();
    }

    private void writeSourceInformation(SourceInformation sourceInfo)
    {
        this.builder.append('[');
        writeString(sourceInfo.getSourceId());
        this.builder.append(", ").append(sourceInfo.getStartLine())
                .append(", ").append(sourceInfo.getStartColumn())
                .append(", ").append(sourceInfo.getLine())
                .append(", ").append(sourceInfo.getColumn())
                .append(", ").append(sourceInfo.getEndLine())
                .append(", ").append(sourceInfo.getEndColumn())
                .append(']');
    }

    private void writeString(String string)
    {
        if (TextTools.indexOfUnpairedSurrogate(string) != -1)
        {
            throw newException("unpaired surrogate", "'" + StringEscape.escape(string) + "'");
        }
        this.builder.append('"');
        for (int i = 0; i < string.length(); i++)
        {
            writeChar(string.charAt(i));
        }
        this.builder.append('"');
    }

    private void writeChar(char c)
    {
        switch (c)
        {
            case '"':
            case '\\':
            {
                this.builder.append('\\').append(c);
                break;
            }
            case '\b':
            {
                this.builder.append("\\b");
                break;
            }
            case '\f':
            {
                this.builder.append("\\f");
                break;
            }
            case '\n':
            {
                this.builder.append("\\n");
                break;
            }
            case '\r':
            {
                this.builder.append("\\r");
                break;
            }
            case '\t':
            {
                this.builder.append("\\t");
                break;
            }
            default:
            {
                if ((c < 0x20) || (c > 0x7F))
                {
                    this.builder.append('\\').append('u')
                            .append(HEX_DIGITS[c >> 12])
                            .append(HEX_DIGITS[(c >> 8) & 0xF])
                            .append(HEX_DIGITS[(c >> 4) & 0xF])
                            .append(HEX_DIGITS[c & 0xF]);
                }
                else
                {
                    this.builder.append(c);
                }
            }
        }
    }

    private IllegalArgumentException newException(String problem, String detail)
    {
        StringBuilder message = StringEscape.escape(new StringBuilder("Cannot write "), this.name).append(" as text: ").append(problem);
        return new IllegalArgumentException(this.location.appendTo(message).append(": ").append(detail).toString());
    }

    // Dates and times do not use the string form that Pure gives them, which has a time zone

    private static String toText(PureDate date)
    {
        StringBuilder text = new StringBuilder(32).append(date.getYear());
        if (date.hasMonth())
        {
            appendTwoDigits(text.append('-'), date.getMonth());
        }
        if (date.hasDay())
        {
            appendTwoDigits(text.append('-'), date.getDay());
        }
        if (date.hasHour())
        {
            appendTwoDigits(text.append('T'), date.getHour());
        }
        if (date.hasMinute())
        {
            appendTwoDigits(text.append(':'), date.getMinute());
        }
        if (date.hasSecond())
        {
            appendTwoDigits(text.append(':'), date.getSecond());
        }
        if (date.hasSubsecond())
        {
            text.append('.').append(date.getSubsecond());
        }
        return text.toString();
    }

    private static String toText(PureStrictTime time)
    {
        StringBuilder text = new StringBuilder(16);
        appendTwoDigits(text, time.getHour());
        appendTwoDigits(text.append(':'), time.getMinute());
        if (time.hasSecond())
        {
            appendTwoDigits(text.append(':'), time.getSecond());
        }
        if (time.hasSubsecond())
        {
            text.append('.').append(time.getSubsecond());
        }
        return text.toString();
    }

    private static void appendTwoDigits(StringBuilder text, int number)
    {
        if (number < 10)
        {
            text.append('0');
        }
        text.append(number);
    }

    // This does not extend ValueOrReferenceConsumer, which would skip a kind of value that has no method here
    private class ValueWriter implements ValueOrReferenceVisitor<Void>
    {
        @Override
        public Void visit(Reference.InternalReference reference)
        {
            return writeValue("internal", () ->
            {
                int id = reference.getId();
                if ((id < 0) || (id >= PeltTextWriter.this.instanceCount))
                {
                    throw newException("invalid internal id", Integer.toString(id));
                }
                PeltTextWriter.this.builder.append(id);
            });
        }

        @Override
        public Void visit(Reference.ExternalReference reference)
        {
            return writeValue("external", reference.getId());
        }

        @Override
        public Void visit(Value.BooleanValue value)
        {
            return writeValue("Boolean", () -> PeltTextWriter.this.builder.append(value.getValue().booleanValue()));
        }

        @Override
        public Void visit(Value.ByteValue value)
        {
            return writeValue("Byte", () -> PeltTextWriter.this.builder.append(value.getValue().intValue()));
        }

        @Override
        public Void visit(Value.DateValue value)
        {
            return writeValue("Date", toText(value.getValue()));
        }

        @Override
        public Void visit(Value.DateTimeValue value)
        {
            return writeValue("DateTime", toText(value.getValue()));
        }

        @Override
        public Void visit(Value.StrictDateValue value)
        {
            return writeValue("StrictDate", toText(value.getValue()));
        }

        @Override
        public Void visit(Value.LatestDateValue value)
        {
            return writeValue("LatestDate", () -> PeltTextWriter.this.builder.append("null"));
        }

        @Override
        public Void visit(Value.IntegerValue value)
        {
            return writeValue("Integer", value.getValue().toString());
        }

        @Override
        public Void visit(Value.FloatValue value)
        {
            return writeValue("Float", () ->
            {
                // The compiler makes Floats canonical, so one that is not canonical is a mistake in whatever made it
                BigDecimal number = value.getValue();
                if (!number.equals(NumberTools.canonicalizePureFloat(number)))
                {
                    throw newException("non-canonical Float", number.toString());
                }
                writeString(number.toPlainString());
            });
        }

        @Override
        public Void visit(Value.DecimalValue value)
        {
            return writeValue("Decimal", NumberTools.toCanonicalPureDecimal(value.getValue()));
        }

        @Override
        public Void visit(Value.StrictTimeValue value)
        {
            return writeValue("StrictTime", toText(value.getValue()));
        }

        @Override
        public Void visit(Value.StringValue value)
        {
            return writeValue("String", value.getValue());
        }

        private Void writeValue(String kind, String string)
        {
            return writeValue(kind, () -> writeString(string));
        }

        private Void writeValue(String kind, Runnable valueWriter)
        {
            PeltTextWriter.this.builder.append('{');
            writeKeyAndValue(kind, valueWriter);
            PeltTextWriter.this.builder.append('}');
            return null;
        }
    }

    // This does not extend BackReferenceConsumer, which would skip a kind of back reference that has no method here
    private class BackReferenceWriter implements BackReferenceVisitor<Void>
    {
        @Override
        public Void visit(BackReference.Application application)
        {
            return writeBackReference("application", application.getFunctionExpression());
        }

        @Override
        public Void visit(BackReference.ModelElement modelElement)
        {
            return writeBackReference("modelElement", modelElement.getElement());
        }

        @Override
        public Void visit(BackReference.PropertyFromAssociation propertyFromAssociation)
        {
            return writeBackReference("propertyFromAssociation", propertyFromAssociation.getProperty());
        }

        @Override
        public Void visit(BackReference.QualifiedPropertyFromAssociation qualifiedPropertyFromAssociation)
        {
            return writeBackReference("qualifiedPropertyFromAssociation", qualifiedPropertyFromAssociation.getQualifiedProperty());
        }

        @Override
        public Void visit(BackReference.ReferenceUsage referenceUsage)
        {
            writeObject(() -> writeMember("referenceUsage", () -> writeObject(() ->
            {
                writeMember("owner", referenceUsage.getOwner());
                writeMember("property", referenceUsage.getProperty());
                writeMember("offset", referenceUsage.getOffset());
                if (referenceUsage.getSourceInformation() != null)
                {
                    writeMember("sourceInformation", referenceUsage.getSourceInformation());
                }
            })));
            return null;
        }

        @Override
        public Void visit(BackReference.Specialization specialization)
        {
            return writeBackReference("specialization", specialization.getGeneralization());
        }

        private Void writeBackReference(String kind, String referenceId)
        {
            writeObject(() -> writeMember(kind, referenceId));
            return null;
        }
    }
}
