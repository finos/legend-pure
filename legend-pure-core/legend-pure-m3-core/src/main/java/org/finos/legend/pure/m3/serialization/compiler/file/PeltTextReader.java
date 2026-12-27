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

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.impl.utility.ArrayIterate;
import org.finos.legend.pure.m3.serialization.compiler.element.InstanceData;
import org.finos.legend.pure.m3.serialization.compiler.element.PropertyValues;
import org.finos.legend.pure.m3.serialization.compiler.element.Reference;
import org.finos.legend.pure.m3.serialization.compiler.element.SerializableConcreteElement;
import org.finos.legend.pure.m3.serialization.compiler.element.Value;
import org.finos.legend.pure.m3.serialization.compiler.element.ValueOrReference;
import org.finos.legend.pure.m3.serialization.compiler.metadata.BackReference;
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
import org.finos.legend.pure.m4.coreinstance.primitive.date.DateFunctions;
import org.finos.legend.pure.m4.coreinstance.primitive.date.PureDate;
import org.finos.legend.pure.m4.coreinstance.primitive.strictTime.PureStrictTime;
import org.finos.legend.pure.m4.coreinstance.primitive.strictTime.StrictTimeFunctions;
import org.finos.legend.pure.m4.serialization.grammar.StringEscape;
import org.finos.legend.pure.m4.tools.NumberTools;
import org.finos.legend.pure.m4.tools.TextTools;

import java.math.BigInteger;
import java.util.Iterator;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the content of a PELT file from the text that {@link PeltTextWriter} writes, or that another implementation
 * does.
 * <p>
 * The layout of the text does not matter, nor does the order of the keys in an object. The rest does. The reader rejects
 * text that differs from what the writer would write for the same content in any way that a JSON parser can see, other
 * than the order of keys. It never corrects anything, so a mistake in the text is found, and not hidden: an unknown or
 * missing key, a number that is not a canonical numeral, or a list that should be sorted and is not.
 */
public final class PeltTextReader
{
    private static final ObjectReader JSON_READER = new ObjectMapper().reader()
            .with(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    // Canonical numerals: a negative one has a digit other than 0 before any exponent
    private static final String SIGN_AND_WHOLE = "(?:-(?=[0.]*[1-9]))?(?:0|[1-9][0-9]*)";
    private static final Pattern INTEGER = Pattern.compile(SIGN_AND_WHOLE);
    private static final Pattern FLOAT = Pattern.compile(SIGN_AND_WHOLE + "\\.(?:0|[0-9]*[1-9])");
    private static final Pattern DECIMAL = Pattern.compile(SIGN_AND_WHOLE + "(?:\\.[0-9]+|E[1-9][0-9]*)?");

    private static final Pattern DATE = Pattern.compile("(0|-?[1-9][0-9]*)(?:-([0-9]{2})(?:-([0-9]{2})(?:T([0-9]{2})(?::([0-9]{2})(?::([0-9]{2})(?:\\.([0-9]+))?)?)?)?)?)?");
    private static final Pattern STRICT_TIME = Pattern.compile("([0-9]{2}):([0-9]{2})(?::([0-9]{2})(?:\\.([0-9]+))?)?");

    // Where the reader is, for error messages
    private final PeltTextLocation location = new PeltTextLocation();

    // The number of instances in the element, if the content is an element
    private int instanceCount;

    private PeltTextReader()
    {
    }

    /**
     * Read the content of a PELT file from text.
     *
     * @param text text
     * @return content, of one of the classes listed at {@link PeltFile#getContent}
     * @throws IllegalArgumentException if the text is not valid JSON, or if it does not hold the content of a PELT file
     *                                  as {@link PeltTextWriter} would write it, apart from layout and the order of keys
     */
    public static Object read(String text)
    {
        JsonNode node;
        try
        {
            node = JSON_READER.readTree(text);
        }
        catch (JsonProcessingException e)
        {
            throw new IllegalArgumentException("Cannot read PELT content from text: invalid JSON: " + e.getMessage(), e);
        }
        return new PeltTextReader().readContent(node);
    }

    private Object readContent(JsonNode node)
    {
        String kind = readMember(node, "kind", this::readString);
        switch (kind)
        {
            case "element":
            {
                return readElement(node);
            }
            case "manifest":
            {
                return readManifest(node);
            }
            case "sourceMetadata":
            {
                return readSourceMetadata(node);
            }
            case "externalReferences":
            {
                return readExternalReferenceMetadata(node);
            }
            case "elementBackReferences":
            {
                return readElementBackReferenceMetadata(node);
            }
            case "backReferenceIndex":
            {
                return readBackReferenceIndex(node);
            }
            case "functionNames":
            {
                return readFunctionNameMetadata(node);
            }
            default:
            {
                throw newException("unknown kind of content", kind);
            }
        }
    }

    // Elements

    private SerializableConcreteElement readElement(JsonNode node)
    {
        checkKeys(node, "kind", "path", "referenceIdVersion", "instances");
        this.instanceCount = node.path("instances").size();
        String path = readMember(node, "path", this::readString);
        int referenceIdVersion = readMember(node, "referenceIdVersion", this::readInt);
        MutableList<InstanceData> instances = readNonEmptyArrayMember(node, "instances", this::readInstance);
        return SerializableConcreteElement.newSerializableConcreteElement(path, referenceIdVersion, instances.toImmutable());
    }

    private InstanceData readInstance(JsonNode node)
    {
        checkKeys(node, "name", "classifier", "sourceInformation", "referenceId", "compileStates", "properties");
        return InstanceData.newInstanceData(
                readOptionalMember(node, "name", this::readString),
                readMember(node, "classifier", this::readString),
                readOptionalMember(node, "sourceInformation", this::readSourceInformation),
                readOptionalMember(node, "referenceId", this::readString),
                CompileStateSet.toBitSet(readSortedArrayMember(node, "compileStates", this::readCompileState, state -> state)),
                readArrayMember(node, "properties", this::readProperty).toImmutable());
    }

    private CompileState readCompileState(JsonNode node)
    {
        String name = readString(node);
        CompileState state = ArrayIterate.detect(CompileState.values(), s -> s.name().equals(name));
        if (state == null)
        {
            throw newException("unknown compile state", name);
        }
        return state;
    }

    private PropertyValues readProperty(JsonNode node)
    {
        checkKeys(node, "name", "sourceType", "values");
        return PropertyValues.newPropertyValues(
                readMember(node, "name", this::readString),
                readMember(node, "sourceType", this::readString),
                readArrayMember(node, "values", this::readValue).toImmutable());
    }

    private ValueOrReference readValue(JsonNode node)
    {
        String kind = getOnlyKey(node);
        switch (kind)
        {
            case "internal":
            {
                return Reference.newInternalReference(readMember(node, kind, this::readInternalId));
            }
            case "external":
            {
                return Reference.newExternalReference(readMember(node, kind, this::readString));
            }
            case "Boolean":
            {
                return Value.newBooleanValue(readMember(node, kind, this::readBoolean));
            }
            case "Byte":
            {
                return Value.newByteValue(readMember(node, kind, this::readByte));
            }
            case "Date":
            {
                return Value.newDateValue(readMember(node, kind, this::readDate));
            }
            case "StrictDate":
            {
                return Value.newStrictDateValue(readMember(node, kind, this::readDate));
            }
            case "DateTime":
            {
                return Value.newDateTimeValue(readMember(node, kind, this::readDate));
            }
            case "LatestDate":
            {
                return readMember(node, kind, this::readLatestDate);
            }
            case "Integer":
            {
                return readMember(node, kind, this::readInteger);
            }
            case "Float":
            {
                return readMember(node, kind, n -> Value.newFloatValue(readMatchingString(n, FLOAT, "canonical Float").group()));
            }
            case "Decimal":
            {
                // the exponent can still be out of range
                return readMember(node, kind, n ->
                {
                    String numeral = readMatchingString(n, DECIMAL, "canonical Decimal").group();
                    return create(() -> Value.newDecimalValue(numeral));
                });
            }
            case "StrictTime":
            {
                return Value.newStrictTimeValue(readMember(node, kind, this::readStrictTime));
            }
            case "String":
            {
                return Value.newStringValue(readMember(node, kind, this::readString));
            }
            default:
            {
                throw newException("unknown kind of value", kind);
            }
        }
    }

    private int readInternalId(JsonNode node)
    {
        int id = readInt(node);
        if ((id < 0) || (id >= this.instanceCount))
        {
            throw newException("invalid internal id", Integer.toString(id));
        }
        return id;
    }

    private boolean readBoolean(JsonNode node)
    {
        if (!node.isBoolean())
        {
            throw newUnexpectedException("true or false", node);
        }
        return node.booleanValue();
    }

    private byte readByte(JsonNode node)
    {
        int value = readInt(node);
        if (value != (byte) value)
        {
            throw newException("invalid Byte", Integer.toString(value));
        }
        return (byte) value;
    }

    private Value.LatestDateValue readLatestDate(JsonNode node)
    {
        if (!node.isNull())
        {
            throw newUnexpectedException("null", node);
        }
        return Value.newLatestDateValue();
    }

    private Value.IntegerValue readInteger(JsonNode node)
    {
        Number value = NumberTools.parsePureInteger(readMatchingString(node, INTEGER, "canonical Integer").group());
        return (value instanceof Integer) ? Value.newIntegerValue(value.intValue()) :
               (value instanceof Long) ? Value.newIntegerValue(value.longValue()) :
               Value.newIntegerValue((BigInteger) value);
    }

    private PureDate readDate(JsonNode node)
    {
        Matcher matcher = readMatchingString(node, DATE, "date");
        // the parts can still be out of range
        return create(() ->
        {
            int year = Integer.parseInt(matcher.group(1));
            if (matcher.group(2) == null)
            {
                return DateFunctions.newPureDate(year);
            }
            int month = Integer.parseInt(matcher.group(2));
            if (matcher.group(3) == null)
            {
                return DateFunctions.newPureDate(year, month);
            }
            int day = Integer.parseInt(matcher.group(3));
            if (matcher.group(4) == null)
            {
                return DateFunctions.newPureDate(year, month, day);
            }
            int hour = Integer.parseInt(matcher.group(4));
            if (matcher.group(5) == null)
            {
                return DateFunctions.newPureDate(year, month, day, hour);
            }
            int minute = Integer.parseInt(matcher.group(5));
            if (matcher.group(6) == null)
            {
                return DateFunctions.newPureDate(year, month, day, hour, minute);
            }
            int second = Integer.parseInt(matcher.group(6));
            if (matcher.group(7) == null)
            {
                return DateFunctions.newPureDate(year, month, day, hour, minute, second);
            }
            return DateFunctions.newPureDate(year, month, day, hour, minute, second, matcher.group(7));
        });
    }

    private PureStrictTime readStrictTime(JsonNode node)
    {
        Matcher matcher = readMatchingString(node, STRICT_TIME, "time");
        // the parts can still be out of range
        return this.<PureStrictTime>create(() ->
        {
            int hour = Integer.parseInt(matcher.group(1));
            int minute = Integer.parseInt(matcher.group(2));
            if (matcher.group(3) == null)
            {
                return StrictTimeFunctions.newPureStrictTime(hour, minute);
            }
            int second = Integer.parseInt(matcher.group(3));
            if (matcher.group(4) == null)
            {
                return StrictTimeFunctions.newPureStrictTime(hour, minute, second);
            }
            return StrictTimeFunctions.newPureStrictTime(hour, minute, second, matcher.group(4));
        });
    }

    // Module metadata. The builders sort what must be sorted, and merge or drop duplicates, so the order is checked here.

    private ModuleManifest readManifest(JsonNode node)
    {
        checkKeys(node, "kind", "module", "dependencies", "elements");
        return ModuleManifest.builder()
                .withModuleName(readMember(node, "module", this::readString))
                .withDependencies(readSortedArrayMember(node, "dependencies", this::readString, dependency -> dependency))
                .withElements(readSortedArrayMember(node, "elements", this::readElementMetadata, ConcreteElementMetadata::getPath))
                .build();
    }

    private ConcreteElementMetadata readElementMetadata(JsonNode node)
    {
        checkKeys(node, "path", "classifier", "sourceInformation");
        String path = readMember(node, "path", this::readString);
        String classifier = readMember(node, "classifier", this::readString);
        SourceInformation sourceInfo = readMember(node, "sourceInformation", this::readSourceInformation);
        return create(() -> new ConcreteElementMetadata(path, classifier, sourceInfo));
    }

    private ModuleSourceMetadata readSourceMetadata(JsonNode node)
    {
        checkKeys(node, "kind", "module", "sources");
        ModuleSourceMetadata.Builder builder = ModuleSourceMetadata.builder()
                .withModuleName(readMember(node, "module", this::readString))
                .withSources(readSortedArrayMember(node, "sources", this::readSource, SourceMetadata::getSourceId));
        // the builder checks that the sources belong to the module
        return create(builder::build);
    }

    private SourceMetadata readSource(JsonNode node)
    {
        checkKeys(node, "sourceId", "sections");
        return SourceMetadata.builder()
                .withSourceId(readMember(node, "sourceId", this::readString))
                .withSections(readArrayMember(node, "sections", this::readSection))
                .build();
    }

    private SourceSectionMetadata readSection(JsonNode node)
    {
        checkKeys(node, "parser", "elements");
        return SourceSectionMetadata.builder()
                .withParser(readMember(node, "parser", this::readString))
                .withElements(readArrayMember(node, "elements", this::readString))
                .build();
    }

    private ModuleExternalReferenceMetadata readExternalReferenceMetadata(JsonNode node)
    {
        checkKeys(node, "kind", "module", "referenceIdVersion", "elements");
        ModuleExternalReferenceMetadata.Builder builder = ModuleExternalReferenceMetadata.builder()
                .withModuleName(readMember(node, "module", this::readString))
                .withReferenceIdVersion(readMember(node, "referenceIdVersion", this::readInt));
        readSortedArrayMember(node, "elements", this::readElementExternalReferences, ElementExternalReferenceMetadata::getElementPath)
                .forEach(builder::addElementExternalReferenceMetadata);
        return builder.build();
    }

    private ElementExternalReferenceMetadata readElementExternalReferences(JsonNode node)
    {
        checkKeys(node, "path", "references");
        return ElementExternalReferenceMetadata.builder()
                .withElementPath(readMember(node, "path", this::readString))
                .withExternalReferences(readSortedArrayMember(node, "references", this::readString, reference -> reference))
                .build();
    }

    private ElementBackReferenceMetadata readElementBackReferenceMetadata(JsonNode node)
    {
        checkKeys(node, "kind", "path", "referenceIdVersion", "instances");
        ElementBackReferenceMetadata.Builder builder = ElementBackReferenceMetadata.builder()
                .withElementPath(readMember(node, "path", this::readString))
                .withReferenceIdVersion(readMember(node, "referenceIdVersion", this::readInt));
        readSortedArrayMember(node, "instances", instance -> readInstanceBackReferences(instance, builder), referenceId -> referenceId);
        return builder.build();
    }

    private String readInstanceBackReferences(JsonNode node, ElementBackReferenceMetadata.Builder builder)
    {
        checkKeys(node, "referenceId", "backReferences");
        String referenceId = readMember(node, "referenceId", this::readString);
        MutableList<BackReference> backReferences = readMember(node, "backReferences", n -> checkSorted(readNonEmptyArray(n, this::readBackReference), backReference -> backReference));
        builder.addInstanceBackReferenceMetadata(referenceId, backReferences);
        return referenceId;
    }

    private BackReference readBackReference(JsonNode node)
    {
        String kind = getOnlyKey(node);
        switch (kind)
        {
            case "application":
            {
                return BackReference.newApplication(readMember(node, kind, this::readString));
            }
            case "modelElement":
            {
                return BackReference.newModelElement(readMember(node, kind, this::readString));
            }
            case "propertyFromAssociation":
            {
                return BackReference.newPropertyFromAssociation(readMember(node, kind, this::readString));
            }
            case "qualifiedPropertyFromAssociation":
            {
                return BackReference.newQualifiedPropertyFromAssociation(readMember(node, kind, this::readString));
            }
            case "referenceUsage":
            {
                return readMember(node, kind, this::readReferenceUsage);
            }
            case "specialization":
            {
                return BackReference.newSpecialization(readMember(node, kind, this::readString));
            }
            default:
            {
                throw newException("unknown kind of back reference", kind);
            }
        }
    }

    private BackReference.ReferenceUsage readReferenceUsage(JsonNode node)
    {
        checkKeys(node, "owner", "property", "offset", "sourceInformation");
        return BackReference.newReferenceUsage(
                readMember(node, "owner", this::readString),
                readMember(node, "property", this::readString),
                readMember(node, "offset", this::readInt),
                readOptionalMember(node, "sourceInformation", this::readSourceInformation));
    }

    private ModuleBackReferenceIndex readBackReferenceIndex(JsonNode node)
    {
        checkKeys(node, "kind", "module", "elements");
        return ModuleBackReferenceIndex.builder()
                .withModuleName(readMember(node, "module", this::readString))
                .addElementPaths(readSortedArrayMember(node, "elements", this::readString, path -> path))
                .build();
    }

    private ModuleFunctionNameMetadata readFunctionNameMetadata(JsonNode node)
    {
        checkKeys(node, "kind", "module", "functionNames");
        ModuleFunctionNameMetadata.Builder builder = ModuleFunctionNameMetadata.builder()
                .withModuleName(readMember(node, "module", this::readString));
        readSortedArrayMember(node, "functionNames", this::readFunctionsByName, FunctionsByName::getFunctionName)
                .forEach(builder::addFunctionsByName);
        return builder.build();
    }

    private FunctionsByName readFunctionsByName(JsonNode node)
    {
        checkKeys(node, "name", "functions");
        return FunctionsByName.builder()
                .withFunctionName(readMember(node, "name", this::readString))
                .withFunctions(readSortedArrayMember(node, "functions", this::readString, function -> function))
                .build();
    }

    // Objects

    private void checkKeys(JsonNode node, String... keys)
    {
        for (Iterator<String> iterator = node.fieldNames(); iterator.hasNext(); )
        {
            String key = iterator.next();
            if (!ArrayIterate.contains(keys, key))
            {
                throw newException("unknown key", key);
            }
        }
    }

    private String getOnlyKey(JsonNode node)
    {
        if (!node.isObject() || (node.size() != 1))
        {
            throw newUnexpectedException("an object with one key", node);
        }
        return node.fieldNames().next();
    }

    private <T> T readMember(JsonNode node, String key, Function<? super JsonNode, ? extends T> reader)
    {
        T value = readOptionalMember(node, key, reader);
        if (value == null)
        {
            throw newException("missing key", key);
        }
        return value;
    }

    private <T> T readOptionalMember(JsonNode node, String key, Function<? super JsonNode, ? extends T> reader)
    {
        if (!node.isObject())
        {
            throw newUnexpectedException("an object", node);
        }
        JsonNode member = node.get(key);
        if (member == null)
        {
            return null;
        }
        this.location.enterKey(key);
        T value = reader.apply(member);
        this.location.leave();
        return value;
    }

    // Arrays

    private <T> MutableList<T> readArrayMember(JsonNode node, String key, Function<? super JsonNode, ? extends T> itemReader)
    {
        return readMember(node, key, member -> readArray(member, itemReader));
    }

    private <T> MutableList<T> readNonEmptyArrayMember(JsonNode node, String key, Function<? super JsonNode, ? extends T> itemReader)
    {
        return readMember(node, key, member -> readNonEmptyArray(member, itemReader));
    }

    private <T, K extends Comparable<? super K>> MutableList<T> readSortedArrayMember(JsonNode node, String key, Function<? super JsonNode, ? extends T> itemReader, Function<? super T, ? extends K> sortKey)
    {
        return readMember(node, key, member -> checkSorted(readArray(member, itemReader), sortKey));
    }

    private <T> MutableList<T> readArray(JsonNode node, Function<? super JsonNode, ? extends T> itemReader)
    {
        if (!node.isArray())
        {
            throw newUnexpectedException("an array", node);
        }
        MutableList<T> items = Lists.mutable.withInitialCapacity(node.size());
        for (int i = 0; i < node.size(); i++)
        {
            this.location.enterIndex(i);
            items.add(itemReader.apply(node.get(i)));
            this.location.leave();
        }
        return items;
    }

    private <T> MutableList<T> readNonEmptyArray(JsonNode node, Function<? super JsonNode, ? extends T> itemReader)
    {
        MutableList<T> items = readArray(node, itemReader);
        if (items.isEmpty())
        {
            throw newUnexpectedException("an array with at least one item", node);
        }
        return items;
    }

    private <T, K extends Comparable<? super K>> MutableList<T> checkSorted(MutableList<T> items, Function<? super T, ? extends K> sortKey)
    {
        for (int i = 1; i < items.size(); i++)
        {
            K previous = sortKey.apply(items.get(i - 1));
            K current = sortKey.apply(items.get(i));
            int comparison = previous.compareTo(current);
            if (comparison >= 0)
            {
                this.location.enterIndex(i);
                throw newException((comparison == 0) ? "duplicate item" : "item out of order", current.toString());
            }
        }
        return items;
    }

    // Everything else

    private SourceInformation readSourceInformation(JsonNode node)
    {
        if (!node.isArray() || (node.size() != 7))
        {
            throw newUnexpectedException("an array of a source id and six numbers", node);
        }
        return new SourceInformation(readString(node.get(0)), readInt(node.get(1)), readInt(node.get(2)), readInt(node.get(3)), readInt(node.get(4)), readInt(node.get(5)), readInt(node.get(6)));
    }

    private int readInt(JsonNode node)
    {
        if (!node.isInt())
        {
            throw newUnexpectedException("a 32-bit integer", node);
        }
        return node.intValue();
    }

    private String readString(JsonNode node)
    {
        if (!node.isTextual())
        {
            throw newUnexpectedException("a string", node);
        }
        String string = node.textValue();
        if (TextTools.indexOfUnpairedSurrogate(string) != -1)
        {
            throw newException("unpaired surrogate", string);
        }
        return string;
    }

    private Matcher readMatchingString(JsonNode node, Pattern pattern, String description)
    {
        String string = readString(node);
        Matcher matcher = pattern.matcher(string);
        if (!matcher.matches())
        {
            throw newException("not a " + description, string);
        }
        return matcher;
    }

    /**
     * Create something from what has been read, and if it cannot be created, say where in the text the problem is.
     */
    private <T> T create(Supplier<? extends T> supplier)
    {
        try
        {
            return supplier.get();
        }
        catch (IllegalArgumentException e)
        {
            throw new IllegalArgumentException(newMessage("invalid value").append(": ").append(e.getMessage()).toString(), e);
        }
    }

    private IllegalArgumentException newUnexpectedException(String expected, JsonNode actual)
    {
        return new IllegalArgumentException(newMessage("expected " + expected).append(", got ").append(describe(actual)).toString());
    }

    private static String describe(JsonNode node)
    {
        return node.isObject() ? ("an object with " + node.size() + " keys") :
               node.isArray() ? ("an array of size " + node.size()) :
               node.isMissingNode() ? "nothing" : node.toString();
    }

    private IllegalArgumentException newException(String problem, String detail)
    {
        return new IllegalArgumentException(StringEscape.escape(newMessage(problem).append(": '"), detail).append('\'').toString());
    }

    private StringBuilder newMessage(String problem)
    {
        return this.location.appendTo(new StringBuilder("Cannot read PELT content from text: ").append(problem));
    }
}
