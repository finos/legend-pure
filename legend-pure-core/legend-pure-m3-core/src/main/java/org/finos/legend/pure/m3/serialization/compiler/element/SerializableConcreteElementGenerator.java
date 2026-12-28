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

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.list.ImmutableList;
import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.map.MapIterable;
import org.eclipse.collections.api.map.MutableMap;
import org.eclipse.collections.api.map.primitive.MutableObjectIntMap;
import org.eclipse.collections.impl.factory.primitive.ObjectIntMaps;
import org.finos.legend.pure.m3.navigation.M3Paths;
import org.finos.legend.pure.m3.navigation.M3Properties;
import org.finos.legend.pure.m3.navigation.M3PropertyPaths;
import org.finos.legend.pure.m3.navigation.PackageableElement.PackageableElement;
import org.finos.legend.pure.m3.navigation.PrimitiveUtilities;
import org.finos.legend.pure.m3.navigation.ProcessorSupport;
import org.finos.legend.pure.m3.navigation._package._Package;
import org.finos.legend.pure.m3.navigation.graph.ResolvedGraphPath;
import org.finos.legend.pure.m3.navigation.property.Property;
import org.finos.legend.pure.m3.serialization.compiler.metadata.BackReference;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ElementBackReferenceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.reference.ReferenceIdProvider;
import org.finos.legend.pure.m3.tools.GraphTools;
import org.finos.legend.pure.m4.ModelRepository;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.finos.legend.pure.m4.coreinstance.SourceInformation;
import org.finos.legend.pure.m4.exception.PureCompilationException;
import org.finos.legend.pure.m4.serialization.grammar.StringEscape;
import org.finos.legend.pure.m4.tools.TextTools;

import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Generates the serializable forms of concrete elements from a compiled graph. Everything about a form that depends on
 * the graph is decided here: which instances belong to the element, the order of instances, properties, and values, and
 * which instances have reference ids. A {@link ConcreteElementSerializerExtension} only encodes the form, so every
 * version encodes the same one.
 * <p>
 * An element's form does not hold its back references from other elements, which
 * {@link #generateBackReferences generateBackReferences} gives. It does hold the reference usages among its own
 * instances, sorted by owner, property name, and offset. Those that tie keep their order in the graph.
 */
public class SerializableConcreteElementGenerator
{
    private static final MapIterable<String, ImmutableList<String>> BACK_REFERENCE_PROPERTIES = M3PropertyPaths.BACK_REFERENCE_PROPERTY_PATHS
            .groupByUniqueKey(ImmutableList::getLast, Maps.mutable.ofInitialCapacity(M3PropertyPaths.BACK_REFERENCE_PROPERTY_PATHS.size() + 1))
            .withKeyValue(M3Properties.children, M3PropertyPaths.children)
            .asUnmodifiable();

    private final CoreInstance element;
    private final ReferenceIdProvider referenceIdProvider;
    private final ProcessorSupport processorSupport;
    private final MutableList<Node> nodes = Lists.mutable.empty();
    private final MutableObjectIntMap<CoreInstance> internalIds = ObjectIntMaps.mutable.empty();
    private final MutableMap<CoreInstance, String> classifierPathCache = Maps.mutable.empty();
    private final MutableMap<CoreInstance, ListIterable<PropertyInfo>> propertyInfoCache = Maps.mutable.empty();
    private final MapIterable<CoreInstance, Function<CoreInstance, Value<?>>> primitiveValueGenerators;
    private final MapIterable<CoreInstance, Consumer<CoreInstance>> stubValidators;

    private SerializableConcreteElementGenerator(CoreInstance element, ReferenceIdProvider referenceIdProvider, ProcessorSupport processorSupport)
    {
        this.element = element;
        this.referenceIdProvider = referenceIdProvider;
        this.processorSupport = processorSupport;
        this.primitiveValueGenerators = Maps.mutable.<CoreInstance, Function<CoreInstance, Value<?>>>ofInitialCapacity(11)
                .withKeyValue(this.processorSupport.package_getByUserPath(M3Paths.Boolean), i -> Value.newBooleanValue(PrimitiveUtilities.getBooleanValue(i)))
                .withKeyValue(this.processorSupport.package_getByUserPath(M3Paths.Byte), i -> Value.newByteValue(PrimitiveUtilities.getByteValue(i)))
                .withKeyValue(this.processorSupport.package_getByUserPath(M3Paths.Date), i -> Value.newDateValue(PrimitiveUtilities.getDateValue(i)))
                .withKeyValue(this.processorSupport.package_getByUserPath(M3Paths.DateTime), i -> Value.newDateTimeValue(PrimitiveUtilities.getDateValue(i)))
                .withKeyValue(this.processorSupport.package_getByUserPath(M3Paths.Decimal), i -> Value.newDecimalValue(PrimitiveUtilities.getDecimalValue(i)))
                .withKeyValue(this.processorSupport.package_getByUserPath(M3Paths.Float), i -> Value.newFloatValue(PrimitiveUtilities.getFloatValue(i)))
                .withKeyValue(this.processorSupport.package_getByUserPath(M3Paths.Integer), SerializableConcreteElementGenerator::generateIntegerValue)
                .withKeyValue(this.processorSupport.package_getByUserPath(M3Paths.LatestDate), i -> Value.newLatestDateValue())
                .withKeyValue(this.processorSupport.package_getByUserPath(M3Paths.StrictDate), i -> Value.newStrictDateValue(PrimitiveUtilities.getDateValue(i)))
                .withKeyValue(this.processorSupport.package_getByUserPath(M3Paths.StrictTime), i -> Value.newStrictTimeValue(PrimitiveUtilities.getStrictTimeValue(i)))
                .withKeyValue(this.processorSupport.package_getByUserPath(M3Paths.String), i -> Value.newStringValue(PrimitiveUtilities.getStringValue(i)));
        this.stubValidators = Maps.mutable.<CoreInstance, Consumer<CoreInstance>>ofInitialCapacity(4)
                .withKeyValue(this.processorSupport.package_getByUserPath(M3Paths.EnumStub), this::validateEnumStub)
                .withKeyValue(this.processorSupport.package_getByUserPath(M3Paths.GrammarInfoStub), this::validateGrammarInfoStub)
                .withKeyValue(this.processorSupport.package_getByUserPath(M3Paths.ImportStub), this::validateImportStub)
                .withKeyValue(this.processorSupport.package_getByUserPath(M3Paths.PropertyStub), this::validatePropertyStub);
    }

    /**
     * Generate the serializable form of a concrete element.
     *
     * @param element             concrete element
     * @param referenceIdProvider provider of the reference ids in the form
     * @param processorSupport    processor support for the element's graph
     * @return serializable form of the element
     * @throws IllegalArgumentException if the element has no source information, and so is not a concrete element
     * @throws PureCompilationException if the element holds an unresolved stub, or a string with an unpaired surrogate
     */
    public static SerializableConcreteElement generate(CoreInstance element, ReferenceIdProvider referenceIdProvider, ProcessorSupport processorSupport)
    {
        return newGenerator(element, referenceIdProvider, processorSupport).generate();
    }

    /**
     * Generate the back references that a concrete element has from other elements. They are not part of its serializable
     * form. This gives what the element back reference files of all modules hold for the element, taken together, if the
     * graph has the elements of the same modules.
     * <p>
     * The children of a package are not included, as they are not back references in those files.
     *
     * @param element              concrete element
     * @param referenceIdProvider  provider of the reference ids in the back references
     * @param processorSupport     processor support for the element's graph
     * @param unidentifiedConsumer consumer of the back references that cannot be included because an instance has no
     *                             reference id, such as those from an element that is no longer in the graph
     * @return back references from other elements
     * @throws IllegalArgumentException if the element has no source information, and so is not a concrete element
     */
    public static ElementBackReferenceMetadata generateBackReferences(CoreInstance element, ReferenceIdProvider referenceIdProvider, ProcessorSupport processorSupport, UnidentifiedBackReferenceConsumer unidentifiedConsumer)
    {
        Objects.requireNonNull(unidentifiedConsumer, "unidentified back reference consumer is required");
        return newGenerator(element, referenceIdProvider, processorSupport).generateBackReferences(unidentifiedConsumer);
    }

    private static SerializableConcreteElementGenerator newGenerator(CoreInstance element, ReferenceIdProvider referenceIdProvider, ProcessorSupport processorSupport)
    {
        Objects.requireNonNull(element, "element is required");
        Objects.requireNonNull(referenceIdProvider, "reference id provider is required");
        Objects.requireNonNull(processorSupport, "processor support is required");
        if (element.getSourceInformation() == null)
        {
            throw new IllegalArgumentException(PackageableElement.writeUserPathForPackageableElement(new StringBuilder("Missing source information for "), element).toString());
        }
        return new SerializableConcreteElementGenerator(element, referenceIdProvider, processorSupport);
    }

    private SerializableConcreteElement generate()
    {
        // every instance must have its internal id before any property value can be generated
        collectNodes();
        collectInternalReferenceUsages();
        return SerializableConcreteElement.newSerializableConcreteElement(
                PackageableElement.getUserPathForPackageableElement(this.element),
                this.referenceIdProvider.version(),
                this.nodes.collect(this::generateInstanceData, Lists.mutable.ofInitialCapacity(this.nodes.size())).toImmutable());
    }

    private ElementBackReferenceMetadata generateBackReferences(UnidentifiedBackReferenceConsumer unidentifiedConsumer)
    {
        // back references from the element's own instances are left out, so those instances must be known first
        collectNodes();
        collectInternalReferenceUsages();
        ElementBackReferenceMetadata.Builder builder = ElementBackReferenceMetadata.builder(PackageableElement.getUserPathForPackageableElement(this.element))
                .withReferenceIdVersion(this.referenceIdProvider.version());
        this.nodes.forEach(node ->
        {
            MutableList<BackReference> backReferences = Lists.mutable.empty();
            boolean hasReferenceId = this.referenceIdProvider.hasReferenceId(node.instance);
            getPropertyInfos(node.classifier).forEach(propertyInfo ->
            {
                if (propertyInfo.isBackRef && !M3Properties.children.equals(propertyInfo.name))
                {
                    node.instance.getValueForMetaPropertyToMany(propertyInfo.name).forEach(value ->
                    {
                        if (!this.internalIds.containsKey(value))
                        {
                            BackReference backReference = hasReferenceId ? generateBackReference(propertyInfo.name, value) : null;
                            if (backReference == null)
                            {
                                unidentifiedConsumer.accept(node.instance, propertyInfo.name, value);
                            }
                            else
                            {
                                backReferences.add(backReference);
                            }
                        }
                    });
                }
            });
            if (backReferences.notEmpty())
            {
                // the builder sorts these, and removes duplicates
                builder.addInstanceBackReferenceMetadata(this.referenceIdProvider.getReferenceId(node.instance), backReferences);
            }
        });
        return builder.build();
    }

    // returns null if the back reference is from an instance with no reference id
    private BackReference generateBackReference(String propertyName, CoreInstance value)
    {
        // a reference usage is not referred to by its own reference id, but by that of its owner
        boolean isReferenceUsage = M3Properties.referenceUsages.equals(propertyName);
        CoreInstance from = isReferenceUsage ? value.getValueForMetaPropertyToOne(M3Properties.owner) : value;
        if ((from == null) || !this.referenceIdProvider.hasReferenceId(from))
        {
            return null;
        }

        String fromId = this.referenceIdProvider.getReferenceId(from);
        switch (propertyName)
        {
            case M3Properties.applications:
            {
                return BackReference.newApplication(fromId);
            }
            case M3Properties.modelElements:
            {
                return BackReference.newModelElement(fromId);
            }
            case M3Properties.propertiesFromAssociations:
            {
                return BackReference.newPropertyFromAssociation(fromId);
            }
            case M3Properties.qualifiedPropertiesFromAssociations:
            {
                return BackReference.newQualifiedPropertyFromAssociation(fromId);
            }
            case M3Properties.referenceUsages:
            {
                return BackReference.newReferenceUsage(
                        fromId,
                        PrimitiveUtilities.getStringValue(value.getValueForMetaPropertyToOne(M3Properties.propertyName)),
                        PrimitiveUtilities.getIntegerValue(value.getValueForMetaPropertyToOne(M3Properties.offset)).intValue(),
                        value.getSourceInformation());
            }
            case M3Properties.specializations:
            {
                return BackReference.newSpecialization(fromId);
            }
            default:
            {
                throw new IllegalStateException("Unhandled back reference property: " + propertyName);
            }
        }
    }

    private void collectNodes()
    {
        Deque<CoreInstance> deque = new ArrayDeque<>();
        deque.add(this.element);
        while (!deque.isEmpty())
        {
            CoreInstance instance = deque.pollFirst();
            if (!this.internalIds.containsKey(instance))
            {
                CoreInstance classifier = this.processorSupport.getClassifier(instance);
                validateStub(instance, classifier);
                addNode(instance, classifier);
                getPropertyInfos(classifier).forEach(propertyInfo ->
                {
                    if (!propertyInfo.isBackRef)
                    {
                        instance.getValueForMetaPropertyToMany(propertyInfo.name).forEach(value ->
                        {
                            if (!isExternal(value) && !isPrimitiveType(this.processorSupport.getClassifier(value)))
                            {
                                deque.addLast(value);
                            }
                        });
                    }
                });
            }
        }
    }

    private void collectInternalReferenceUsages()
    {
        // internal reference usages are those whose owners are internal nodes
        MutableList<CoreInstance> internalRefUsages = Lists.mutable.empty();
        this.nodes.forEach(node -> getPropertyInfos(node.classifier).forEach(propertyInfo ->
        {
            if (propertyInfo.isBackRef)
            {
                switch (propertyInfo.name)
                {
                    case M3Properties.referenceUsages:
                    {
                        MutableList<? extends CoreInstance> nodeIntRefUsages = node.instance.getValueForMetaPropertyToMany(propertyInfo.name)
                                .select(refUsage -> this.internalIds.containsKey(refUsage.getValueForMetaPropertyToOne(M3Properties.owner)), Lists.mutable.empty());
                        internalRefUsages.addAll(nodeIntRefUsages.sortThis(this::compareRefUsages));
                        break;
                    }
                    case M3Properties.children:
                    {
                        // we currently do not allow internal elements as package children
                        if (node.instance.getValueForMetaPropertyToMany(propertyInfo.name).anySatisfy(this.internalIds::containsKey))
                        {
                            throw new IllegalStateException("Internal elements not supported as package children");
                        }
                        break;
                    }
                    default:
                    {
                        // the values of the other back reference properties are internal only if they are already nodes
                    }
                }
            }
        }));
        if (internalRefUsages.notEmpty())
        {
            CoreInstance refUsageClassifier = this.processorSupport.package_getByUserPath(M3Paths.ReferenceUsage);
            internalRefUsages.forEach(refUsage -> addNode(refUsage, refUsageClassifier));
        }
    }

    private void addNode(CoreInstance instance, CoreInstance classifier)
    {
        this.internalIds.put(instance, this.nodes.size());
        this.nodes.add(new Node(instance, classifier));
    }

    private InstanceData generateInstanceData(Node node)
    {
        CoreInstance instance = node.instance;
        return InstanceData.newInstanceData(
                generateName(instance),
                getClassifierPath(node.classifier),
                instance.getSourceInformation(),
                this.referenceIdProvider.hasReferenceId(instance) ? this.referenceIdProvider.getReferenceId(instance) : null,
                instance.getCompileStates().toBitSet(),
                generatePropertyValues(node));
    }

    private String generateName(CoreInstance instance)
    {
        String name = instance.getName();
        if (ModelRepository.isAnonymousInstanceName(name))
        {
            return null;
        }
        validateString(name, instance, null);
        return name;
    }

    private ListIterable<PropertyValues> generatePropertyValues(Node node)
    {
        MutableList<PropertyValues> propertyValues = Lists.mutable.empty();
        getPropertyInfos(node.classifier).forEach(propertyInfo ->
        {
            ListIterable<? extends CoreInstance> values = node.instance.getValueForMetaPropertyToMany(propertyInfo.name);
            if (propertyInfo.isBackRef && values.notEmpty())
            {
                // the order of these values can depend on the order of compilation, so they are sorted by internal id
                values = values.select(this.internalIds::containsKey, Lists.mutable.empty()).sortThisBy(this.internalIds::get);
            }
            if (values.notEmpty())
            {
                MutableList<ValueOrReference> generated = values.collect(value -> generateValue(node, propertyInfo, value), Lists.mutable.ofInitialCapacity(values.size()));
                propertyValues.add(PropertyValues.newPropertyValues(propertyInfo.name, propertyInfo.sourceType, generated.asUnmodifiable()));
            }
        });
        return propertyValues.asUnmodifiable();
    }

    private ValueOrReference generateValue(Node node, PropertyInfo propertyInfo, CoreInstance value)
    {
        int internalId = this.internalIds.getIfAbsent(value, -1);
        if (internalId != -1)
        {
            return Reference.newInternalReference(internalId);
        }
        if (isExternal(value))
        {
            return Reference.newExternalReference(this.referenceIdProvider.getReferenceId(value));
        }

        CoreInstance valueClassifier = this.processorSupport.getClassifier(value);
        Function<CoreInstance, Value<?>> generator = this.primitiveValueGenerators.get(valueClassifier);
        if (generator == null)
        {
            StringBuilder builder = new StringBuilder("Expected primitive value, found instance of ");
            PackageableElement.writeUserPathForPackageableElement(builder, valueClassifier);
            throw new IllegalStateException(builder.append(": ").append(value).toString());
        }
        if (M3Paths.String.equals(valueClassifier.getName()))
        {
            validateString(PrimitiveUtilities.getStringValue(value), node.instance, propertyInfo.name);
        }
        return generator.apply(value);
    }

    private static Value<?> generateIntegerValue(CoreInstance instance)
    {
        // The value stays in the type that the graph holds it in. If that is not the smallest type that can hold it,
        // the compiler has a bug, which an encoder reports.
        Number value = PrimitiveUtilities.getIntegerValue(instance);
        return (value instanceof BigInteger) ? Value.newIntegerValue((BigInteger) value) :
               (value instanceof Long) ? Value.newIntegerValue(value.longValue()) :
               Value.newIntegerValue(value.intValue());
    }

    private String getClassifierPath(CoreInstance classifier)
    {
        return this.classifierPathCache.getIfAbsentPutWithKey(classifier, PackageableElement::getUserPathForPackageableElement);
    }

    private void validateStub(CoreInstance instance, CoreInstance classifier)
    {
        Consumer<CoreInstance> stubValidator = this.stubValidators.get(classifier);
        if (stubValidator != null)
        {
            stubValidator.accept(instance);
        }
    }

    private void validateEnumStub(CoreInstance stub)
    {
        if (stub.getValueForMetaPropertyToOne(M3Properties.resolvedEnum) == null)
        {
            StringBuilder builder = new StringBuilder("Unresolved EnumStub");
            ResolvedGraphPath path = GraphTools.findPathToInstanceWithinElement(this.element, stub, this.processorSupport);
            if (path != null)
            {
                path.getGraphPath().writeDescription(builder.append(" at "));
            }
            builder.append(": ");
            String enumName = PrimitiveUtilities.getStringValue(stub.getValueForMetaPropertyToOne(M3Properties.enumName), null);
            if (enumName == null)
            {
                builder.append("no enum name");
            }
            else
            {
                CoreInstance enumeration = stub.getValueForMetaPropertyToOne(M3Properties.enumeration);
                if (this.stubValidators.containsKey(this.processorSupport.getClassifier(enumeration)))
                {
                    // enumeration is an ImportStub: get idOrPath
                    builder.append(PrimitiveUtilities.getStringValue(enumeration.getValueForMetaPropertyToOne(M3Properties.idOrPath), null));
                }
                else
                {
                    PackageableElement.writeUserPathForPackageableElement(builder, enumeration);
                }
                builder.append('.').append(enumName);
            }
            throw new PureCompilationException(getSourceInfoForValidation(stub), builder.toString());
        }
    }

    private void validateGrammarInfoStub(CoreInstance stub)
    {
        if (stub.getValueForMetaPropertyToOne(M3Properties.value) == null)
        {
            StringBuilder builder = new StringBuilder("Unresolved GrammarInfoStub");
            ResolvedGraphPath path = GraphTools.findPathToInstanceWithinElement(this.element, stub, this.processorSupport);
            if (path != null)
            {
                path.getGraphPath().writeDescription(builder.append(" at "));
            }
            builder.append(": ");
            CoreInstance original = stub.getValueForMetaPropertyToOne("original");
            if (original == null)
            {
                builder.append("no original");
            }
            else
            {
                CoreInstance originalClassifier = this.processorSupport.getClassifier(original);
                if (isPrimitiveType(originalClassifier))
                {
                    if (M3Paths.String.equals(originalClassifier.getName()))
                    {
                        builder.append('\'').append(PrimitiveUtilities.getStringValue(original)).append('\'');
                    }
                    else
                    {
                        builder.append(original.getName());
                    }
                }
                else
                {
                    builder.append(original);
                }
            }
            throw new PureCompilationException(getSourceInfoForValidation(stub), builder.toString());
        }
    }

    private void validateImportStub(CoreInstance stub)
    {
        if (stub.getValueForMetaPropertyToOne(M3Properties.resolvedNode) == null)
        {
            StringBuilder builder = new StringBuilder("Unresolved ImportStub");
            ResolvedGraphPath path = GraphTools.findPathToInstanceWithinElement(this.element, stub, this.processorSupport);
            if (path != null)
            {
                path.getGraphPath().writeDescription(builder.append(" at "));
            }
            builder.append(": ");
            String idOrPath = PrimitiveUtilities.getStringValue(stub.getValueForMetaPropertyToOne(M3Properties.idOrPath), null);
            if (idOrPath == null)
            {
                builder.append("no id or path");
            }
            else
            {
                builder.append('\'').append(idOrPath).append('\'');
            }
            throw new PureCompilationException(getSourceInfoForValidation(stub), builder.toString());
        }
    }

    private void validatePropertyStub(CoreInstance stub)
    {
        if (stub.getValueForMetaPropertyToOne(M3Properties.resolvedProperty) == null)
        {
            StringBuilder builder = new StringBuilder("Unresolved PropertyStub");
            ResolvedGraphPath path = GraphTools.findPathToInstanceWithinElement(this.element, stub, this.processorSupport);
            if (path != null)
            {
                path.getGraphPath().writeDescription(builder.append(" at "));
            }
            builder.append(": ");
            String propertyName = PrimitiveUtilities.getStringValue(stub.getValueForMetaPropertyToOne(M3Properties.propertyName), null);
            if (propertyName == null)
            {
                builder.append("no property name");
            }
            else
            {
                CoreInstance owner = stub.getValueForMetaPropertyToOne(M3Properties.owner);
                if (this.stubValidators.containsKey(this.processorSupport.getClassifier(owner)))
                {
                    // owner is an ImportStub: get idOrPath
                    builder.append(PrimitiveUtilities.getStringValue(owner.getValueForMetaPropertyToOne(M3Properties.idOrPath), null));
                }
                else
                {
                    PackageableElement.writeUserPathForPackageableElement(builder, owner);
                }
                builder.append('.').append(propertyName);
            }
            throw new PureCompilationException(getSourceInfoForValidation(stub), builder.toString());
        }
    }

    private void validateString(String string, CoreInstance instance, String propertyName)
    {
        // every string in a form is well-formed, so none has an unpaired surrogate
        if (TextTools.indexOfUnpairedSurrogate(string) != -1)
        {
            StringBuilder builder = new StringBuilder("Unpaired surrogate in ");
            if (propertyName == null)
            {
                builder.append("an instance name");
            }
            else
            {
                builder.append("a value of property '").append(propertyName).append('\'');
            }
            ResolvedGraphPath path = GraphTools.findPathToInstanceWithinElement(this.element, instance, this.processorSupport);
            if (path != null)
            {
                path.getGraphPath().writeDescription(builder.append(" at "));
            }
            StringEscape.escape(builder.append(": '"), string).append('\'');
            throw new PureCompilationException(getSourceInfoForValidation(instance), builder.toString());
        }
    }

    private SourceInformation getSourceInfoForValidation(CoreInstance instance)
    {
        SourceInformation sourceInfo = instance.getSourceInformation();
        return (sourceInfo == null) ? this.element.getSourceInformation() : sourceInfo;
    }

    private ListIterable<PropertyInfo> getPropertyInfos(CoreInstance classifier)
    {
        return this.propertyInfoCache.getIfAbsentPut(classifier, () ->
        {
            MapIterable<String, CoreInstance> propertiesByName = this.processorSupport.class_getSimplePropertiesByName(classifier);
            MutableList<PropertyInfo> infos = Lists.mutable.ofInitialCapacity(propertiesByName.size());
            propertiesByName.forEachKeyValue((name, property) -> infos.add(computePropertyInfo(name, property)));
            return infos.sortThisBy(pi -> pi.name);
        });
    }

    private PropertyInfo computePropertyInfo(String name, CoreInstance property)
    {
        String sourceType = getClassifierPath(Property.getPropertySourceType(property, this.processorSupport));
        return new PropertyInfo(name, sourceType, isBackReferenceProperty(name, property));
    }

    private boolean isBackReferenceProperty(String propertyName, CoreInstance property)
    {
        ImmutableList<String> propertyPath = BACK_REFERENCE_PROPERTIES.get(propertyName);
        return (propertyPath != null) && propertyPath.equals(Property.calculatePropertyPath(property, this.processorSupport));
    }

    private boolean isPrimitiveType(CoreInstance classifier)
    {
        return this.primitiveValueGenerators.containsKey(classifier);
    }

    private boolean isExternal(CoreInstance instance)
    {
        if (this.element == instance)
        {
            return false;
        }

        SourceInformation sourceInfo = instance.getSourceInformation();
        return (sourceInfo == null) ? _Package.isPackage(instance, this.processorSupport) : !this.element.getSourceInformation().subsumes(sourceInfo);
    }

    private int compareRefUsages(CoreInstance refUsage1, CoreInstance refUsage2)
    {
        int ownerId1 = this.internalIds.get(refUsage1.getValueForMetaPropertyToOne(M3Properties.owner));
        int ownerId2 = this.internalIds.get(refUsage2.getValueForMetaPropertyToOne(M3Properties.owner));
        int cmp = Integer.compare(ownerId1, ownerId2);
        if (cmp == 0)
        {
            String propertyName1 = PrimitiveUtilities.getStringValue(refUsage1.getValueForMetaPropertyToOne(M3Properties.propertyName));
            String propertyName2 = PrimitiveUtilities.getStringValue(refUsage2.getValueForMetaPropertyToOne(M3Properties.propertyName));
            cmp = propertyName1.compareTo(propertyName2);
            if (cmp == 0)
            {
                int offset1 = PrimitiveUtilities.getIntegerValue(refUsage1.getValueForMetaPropertyToOne(M3Properties.offset)).intValue();
                int offset2 = PrimitiveUtilities.getIntegerValue(refUsage2.getValueForMetaPropertyToOne(M3Properties.offset)).intValue();
                cmp = Integer.compare(offset1, offset2);
            }
        }
        return cmp;
    }

    /**
     * Consumer of the back references that cannot be given as {@link BackReference}s, because an instance at one end has
     * no reference id.
     */
    @FunctionalInterface
    public interface UnidentifiedBackReferenceConsumer
    {
        /**
         * Accept a back reference.
         *
         * @param instance     instance that has the back reference, which belongs to the element
         * @param propertyName name of the back reference property
         * @param value        value of the property, which does not belong to the element
         */
        void accept(CoreInstance instance, String propertyName, CoreInstance value);
    }

    private static class Node
    {
        private final CoreInstance instance;
        private final CoreInstance classifier;

        private Node(CoreInstance instance, CoreInstance classifier)
        {
            this.instance = instance;
            this.classifier = classifier;
        }
    }

    private static class PropertyInfo
    {
        private final String name;
        private final String sourceType;
        private final boolean isBackRef;

        private PropertyInfo(String name, String sourceType, boolean isBackRef)
        {
            this.name = name;
            this.sourceType = sourceType;
            this.isBackRef = isBackRef;
        }
    }
}
