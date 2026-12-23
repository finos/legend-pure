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
import org.eclipse.collections.api.factory.Sets;
import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.map.MapIterable;
import org.eclipse.collections.api.set.SetIterable;
import org.finos.legend.pure.m3.navigation.M3Properties;
import org.finos.legend.pure.m3.navigation.M3PropertyPaths;
import org.finos.legend.pure.m3.navigation.graph.GraphPath;
import org.finos.legend.pure.m3.serialization.compiler.element.ConcreteElementDifference.Kind;
import org.finos.legend.pure.m3.serialization.compiler.metadata.BackReference;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ElementBackReferenceMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ElementBackReferenceMetadata.InstanceBackReferenceMetadata;
import org.finos.legend.pure.m4.coreinstance.SourceInformation;
import org.finos.legend.pure.m4.coreinstance.compileState.CompileStateSet;
import org.finos.legend.pure.m4.serialization.grammar.StringEscape;
import org.finos.legend.pure.m4.tools.NumberTools;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Finds where two concrete elements differ, given their serializable forms, such as those of the same element from two
 * builds.
 * <p>
 * The comparison starts at the elements themselves and follows their properties to the instances that they lead to,
 * nearest first. Instances are matched by how they are reached and not by their indexes, since one instance more or less
 * changes the index of every instance after it. Where a property has several values, they are matched in order, leaving
 * out those that have no match. Instances with different classifiers never match, and nothing is reported about what is
 * beneath instances that do not match.
 */
public final class ConcreteElementComparer
{
    // These lead back to instances that other properties lead to
    private static final SetIterable<String> BACK_REFERENCE_PROPERTIES = M3PropertyPaths.BACK_REFERENCE_PROPERTY_PATHS.collect(ListIterable::getLast, Sets.mutable.empty());

    // The most pairs of values to consider in matching the values of a property
    private static final long MAX_VALUE_PAIRS = 1L << 24;

    // The most values to include in the description of a property
    private static final int MAX_DESCRIBED_VALUES = 5;

    private final Side first;
    private final Side second;
    private final Consumer<? super ConcreteElementDifference> differenceConsumer;
    private final Deque<InstancePair> instancesToCompare = new ArrayDeque<>();
    private final Deque<PropertyPair> backReferencesToCompare = new ArrayDeque<>();
    private boolean foundDifference = false;

    private ConcreteElementComparer(SerializableConcreteElement first, SerializableConcreteElement second, Consumer<? super ConcreteElementDifference> differenceConsumer)
    {
        this.first = new Side(first, true);
        this.second = new Side(second, false);
        this.differenceConsumer = Objects.requireNonNull(differenceConsumer);
    }

    /**
     * Compare two concrete elements. There are no differences if and only if the two forms are equal.
     * <p>
     * One change can make many differences. In particular, adding a line to a source changes the source information of
     * everything after it. Adding a function also changes the names that the compiler generates for the lambda functions
     * in the functions after it, since those names have the number of the function in its source. To set such differences
     * aside, ignore those of kinds {@link Kind#SOURCE_INFORMATION} and {@link Kind#NAME}. A name that is not generated is
     * usually the value of a property as well.
     *
     * @param first              first element
     * @param second             second element
     * @param differenceConsumer consumer of differences, which are in order of distance from the element, except that
     *                           those in the values of back reference properties come after all others
     */
    public static void compare(SerializableConcreteElement first, SerializableConcreteElement second, Consumer<? super ConcreteElementDifference> differenceConsumer)
    {
        new ConcreteElementComparer(first, second, differenceConsumer).compareElements();
    }

    /**
     * Compare the back references that two concrete elements have from other elements. There are no differences if and
     * only if the two are equal.
     *
     * @param first              back references of the first element
     * @param second             back references of the second element
     * @param differenceConsumer consumer of differences, which are in order of instance reference id
     */
    public static void compareBackReferences(ElementBackReferenceMetadata first, ElementBackReferenceMetadata second, Consumer<? super ConcreteElementDifference> differenceConsumer)
    {
        compareElementData(first.getElementPath(), first.getReferenceIdVersion(), second.getElementPath(), second.getReferenceIdVersion(), differenceConsumer);

        MapIterable<String, ListIterable<BackReference>> firstById = indexBackReferences(first);
        MapIterable<String, ListIterable<BackReference>> secondById = indexBackReferences(second);
        Sets.mutable.withAll(firstById.keysView()).withAll(secondById.keysView()).toSortedList().forEach(id ->
        {
            ListIterable<BackReference> firstBackRefs = firstById.getIfAbsentValue(id, Lists.immutable.empty());
            ListIterable<BackReference> secondBackRefs = secondById.getIfAbsentValue(id, Lists.immutable.empty());
            firstBackRefs.reject(Sets.mutable.withAll(secondBackRefs)::contains)
                    .forEach(backRef -> differenceConsumer.accept(ConcreteElementDifference.newBackReferenceDifference(id, backRef.toString(), null)));
            secondBackRefs.reject(Sets.mutable.withAll(firstBackRefs)::contains)
                    .forEach(backRef -> differenceConsumer.accept(ConcreteElementDifference.newBackReferenceDifference(id, null, backRef.toString())));
        });
    }

    private static MapIterable<String, ListIterable<BackReference>> indexBackReferences(ElementBackReferenceMetadata metadata)
    {
        return metadata.getInstanceBackReferenceMetadata().toMap(InstanceBackReferenceMetadata::getInstanceReferenceId, InstanceBackReferenceMetadata::getBackReferences);
    }

    private static void compareElementData(String firstPath, int firstReferenceIdVersion, String secondPath, int secondReferenceIdVersion, Consumer<? super ConcreteElementDifference> differenceConsumer)
    {
        GraphPath firstGraphPath = GraphPath.buildPath(firstPath, false);
        GraphPath secondGraphPath = GraphPath.buildPath(secondPath, false);
        if (!firstPath.equals(secondPath))
        {
            differenceConsumer.accept(ConcreteElementDifference.newDifference(Kind.ELEMENT_PATH, firstGraphPath, secondGraphPath, null, firstPath, secondPath));
        }
        if (firstReferenceIdVersion != secondReferenceIdVersion)
        {
            differenceConsumer.accept(ConcreteElementDifference.newDifference(Kind.REFERENCE_ID_VERSION, firstGraphPath, secondGraphPath, null, Integer.toString(firstReferenceIdVersion), Integer.toString(secondReferenceIdVersion)));
        }
    }

    private void compareElements()
    {
        compareElementData(this.first.element.getPath(), this.first.element.getReferenceIdVersion(), this.second.element.getPath(), this.second.element.getReferenceIdVersion(), this::report);

        InstancePair elements = new InstancePair(0, 0, null, -1, -1);
        addPair(elements);
        while (!this.instancesToCompare.isEmpty() || !this.backReferencesToCompare.isEmpty())
        {
            if (!this.instancesToCompare.isEmpty())
            {
                compareInstances(this.instancesToCompare.remove());
            }
            else
            {
                compareValues(this.backReferencesToCompare.remove());
            }
        }

        if (!this.foundDifference)
        {
            // Most other differences come with different lists of instances, so these say something only on their own
            compareInstanceLists(elements);
        }
    }

    private void compareInstanceLists(InstancePair elements)
    {
        int firstSize = this.first.pairs.length;
        int secondSize = this.second.pairs.length;
        for (int i = 0, size = Math.max(firstSize, secondSize); i < size; i++)
        {
            boolean inFirst = i < firstSize;
            boolean inSecond = i < secondSize;
            if (!inFirst || !inSecond || !isSameInstance(i))
            {
                // any instance after this one could be different too
                report(Kind.INSTANCE_LIST, elements, null, inFirst ? this.first.describeInstance(i) : null, inSecond ? this.second.describeInstance(i) : null);
                return;
            }
        }
    }

    private boolean isSameInstance(int index)
    {
        // an instance that the element does not lead to is in no pair, and has not been compared
        return (this.first.pairs[index] == this.second.pairs[index]) &&
                ((this.first.pairs[index] != null) || this.first.element.getInstanceData(index).equals(this.second.element.getInstanceData(index)));
    }

    private void compareInstances(InstancePair pair)
    {
        InstanceData firstInstance = this.first.element.getInstanceData(pair.firstIndex);
        InstanceData secondInstance = this.second.element.getInstanceData(pair.secondIndex);
        compareStrings(Kind.CLASSIFIER, pair, firstInstance.getClassifierPath(), secondInstance.getClassifierPath());
        compareStrings(Kind.NAME, pair, firstInstance.getName(), secondInstance.getName());
        if (!Objects.equals(firstInstance.getSourceInformation(), secondInstance.getSourceInformation()))
        {
            report(Kind.SOURCE_INFORMATION, pair, null, describeSourceInformation(firstInstance), describeSourceInformation(secondInstance));
        }
        compareStrings(Kind.REFERENCE_ID, pair, firstInstance.getReferenceId(), secondInstance.getReferenceId());
        if (firstInstance.getCompileStateBitSet() != secondInstance.getCompileStateBitSet())
        {
            report(Kind.COMPILE_STATES, pair, null, describeCompileStates(firstInstance), describeCompileStates(secondInstance));
        }
        compareProperties(pair, firstInstance.getPropertyValues(), secondInstance.getPropertyValues());
    }

    private void compareStrings(Kind kind, InstancePair pair, String firstString, String secondString)
    {
        if (!Objects.equals(firstString, secondString))
        {
            report(kind, pair, null, firstString, secondString);
        }
    }

    private void compareProperties(InstancePair pair, ListIterable<? extends PropertyValues> firstProperties, ListIterable<? extends PropertyValues> secondProperties)
    {
        MutableList<PropertyValues> unmatched = Lists.mutable.withAll(secondProperties);
        boolean sameOrder = true;
        int previous = -1;
        for (PropertyValues firstProperty : firstProperties)
        {
            String name = firstProperty.getPropertyName();
            int index = unmatched.detectIndex(p -> (p != null) && name.equals(p.getPropertyName()));
            if (index == -1)
            {
                report(Kind.PROPERTY, pair, name, this.first.describeValues(firstProperty.getValues()), null);
            }
            else
            {
                PropertyValues secondProperty = unmatched.set(index, null);
                sameOrder = sameOrder && (index > previous);
                previous = index;
                if (!firstProperty.getPropertySourceType().equals(secondProperty.getPropertySourceType()))
                {
                    report(Kind.PROPERTY_SOURCE_TYPE, pair, name, firstProperty.getPropertySourceType(), secondProperty.getPropertySourceType());
                }
                PropertyPair property = new PropertyPair(pair, name, firstProperty.getValues(), secondProperty.getValues());
                if (BACK_REFERENCE_PROPERTIES.contains(name))
                {
                    // once the other properties have been compared, the instances that these lead to have been matched
                    this.backReferencesToCompare.add(property);
                }
                else
                {
                    compareValues(property);
                }
            }
        }
        for (PropertyValues secondProperty : unmatched)
        {
            if (secondProperty != null)
            {
                report(Kind.PROPERTY, pair, secondProperty.getPropertyName(), null, this.second.describeValues(secondProperty.getValues()));
            }
        }
        if (!sameOrder)
        {
            report(Kind.PROPERTY_ORDER, pair, null, describePropertyOrder(firstProperties), describePropertyOrder(secondProperties));
        }
    }

    private void compareValues(PropertyPair property)
    {
        int firstSize = property.firstValues.size();
        int secondSize = property.secondValues.size();
        int[] matches = matchValues(property.firstValues, property.secondValues);
        int firstIndex = 0;
        int secondIndex = 0;
        while ((firstIndex < firstSize) || (secondIndex < secondSize))
        {
            int nextFirst = firstIndex;
            while ((nextFirst < firstSize) && (matches[nextFirst] == -1))
            {
                nextFirst++;
            }
            int nextSecond = (nextFirst < firstSize) ? matches[nextFirst] : secondSize;

            // The values before the next match have no match, so report them side by side
            while ((firstIndex < nextFirst) || (secondIndex < nextSecond))
            {
                reportValues(property, (firstIndex < nextFirst) ? firstIndex++ : -1, (secondIndex < nextSecond) ? secondIndex++ : -1);
            }
            if (nextFirst < firstSize)
            {
                compareMatchingValues(property, firstIndex++, secondIndex++);
            }
        }
    }

    private void compareMatchingValues(PropertyPair property, int firstIndex, int secondIndex)
    {
        int firstInstance = this.first.getInstanceIndex(property.firstValues.get(firstIndex));
        if (firstInstance == -1)
        {
            // values that match and are not instances are equal
            return;
        }
        int secondInstance = this.second.getInstanceIndex(property.secondValues.get(secondIndex));
        if ((this.first.pairs[firstInstance] == null) && (this.second.pairs[secondInstance] == null))
        {
            addPair(new InstancePair(firstInstance, secondInstance, property, firstIndex, secondIndex));
        }
        else if (this.first.pairs[firstInstance] != this.second.pairs[secondInstance])
        {
            // the property has an instance more than once, and the second time it is with a different instance
            reportValues(property, firstIndex, secondIndex);
        }
    }

    private void addPair(InstancePair pair)
    {
        this.first.pairs[pair.firstIndex] = pair;
        this.second.pairs[pair.secondIndex] = pair;
        this.instancesToCompare.add(pair);
    }

    /**
     * Match values in order. Values that match by a strict rule are matched first, and then the values between them by
     * the next rule, so that a value which has been added or removed does not affect how the others match.
     *
     * @return for each of the first values, the index of the matching second value, or -1 if there is none
     */
    private int[] matchValues(ListIterable<ValueOrReference> firstValues, ListIterable<ValueOrReference> secondValues)
    {
        int[] matches = new int[firstValues.size()];
        Arrays.fill(matches, -1);
        for (MatchRule rule : MatchRule.values())
        {
            int firstStart = 0;
            int secondStart = 0;
            for (int i = 0; i <= matches.length; i++)
            {
                if ((i == matches.length) || (matches[i] != -1))
                {
                    int secondEnd = (i == matches.length) ? secondValues.size() : matches[i];
                    matchValues(rule, firstValues, firstStart, i, secondValues, secondStart, secondEnd, matches);
                    firstStart = i + 1;
                    secondStart = secondEnd + 1;
                }
            }
        }
        return matches;
    }

    /**
     * Match as many of the values in a range as possible by the given rule.
     */
    private void matchValues(MatchRule rule, ListIterable<ValueOrReference> firstValues, int firstStart, int firstEnd, ListIterable<ValueOrReference> secondValues, int secondStart, int secondEnd, int[] matches)
    {
        int i = firstStart;
        int j = secondStart;
        while ((i < firstEnd) && (j < secondEnd) && isMatch(rule, firstValues.get(i), secondValues.get(j)))
        {
            matches[i++] = j++;
        }
        int iEnd = firstEnd;
        int jEnd = secondEnd;
        while ((i < iEnd) && (j < jEnd) && isMatch(rule, firstValues.get(iEnd - 1), secondValues.get(jEnd - 1)))
        {
            matches[--iEnd] = --jEnd;
        }
        if ((i == iEnd) || (j == jEnd) || (((long) (iEnd - i) * (jEnd - j)) > MAX_VALUE_PAIRS))
        {
            return;
        }

        // counts[m][n] is the most matches there can be between the last m of the first values and the last n of the second
        int[][] counts = new int[iEnd - i + 1][jEnd - j + 1];
        for (int m = 1; m < counts.length; m++)
        {
            for (int n = 1; n < counts[m].length; n++)
            {
                counts[m][n] = isMatch(rule, firstValues.get(iEnd - m), secondValues.get(jEnd - n)) ?
                               (counts[m - 1][n - 1] + 1) :
                               Math.max(counts[m - 1][n], counts[m][n - 1]);
            }
        }
        while ((i < iEnd) && (j < jEnd))
        {
            if (isMatch(rule, firstValues.get(i), secondValues.get(j)))
            {
                matches[i++] = j++;
            }
            else if (counts[iEnd - i - 1][jEnd - j] >= counts[iEnd - i][jEnd - j - 1])
            {
                i++;
            }
            else
            {
                j++;
            }
        }
    }

    private boolean isMatch(MatchRule rule, ValueOrReference firstValue, ValueOrReference secondValue)
    {
        int firstIndex = this.first.getInstanceIndex(firstValue);
        int secondIndex = this.second.getInstanceIndex(secondValue);
        if ((firstIndex == -1) || (secondIndex == -1))
        {
            return (firstIndex == secondIndex) && firstValue.equals(secondValue);
        }
        if ((this.first.pairs[firstIndex] != null) || (this.second.pairs[secondIndex] != null))
        {
            return this.first.pairs[firstIndex] == this.second.pairs[secondIndex];
        }
        InstanceData firstInstance = this.first.element.getInstanceData(firstIndex);
        InstanceData secondInstance = this.second.element.getInstanceData(secondIndex);
        if (!firstInstance.getClassifierPath().equals(secondInstance.getClassifierPath()))
        {
            return false;
        }
        switch (rule)
        {
            case SAME_OWN_VALUES:
            {
                return Objects.equals(firstInstance.getName(), secondInstance.getName()) &&
                        this.first.getOwnValues(firstIndex).equals(this.second.getOwnValues(secondIndex));
            }
            case SAME_NAME:
            {
                return Objects.equals(firstInstance.getName(), secondInstance.getName()) &&
                        Objects.equals(getNameProperty(firstInstance), getNameProperty(secondInstance));
            }
            default:
            {
                return true;
            }
        }
    }

    private void reportValues(PropertyPair property, int firstIndex, int secondIndex)
    {
        report(ConcreteElementDifference.newDifference(Kind.VALUE,
                (firstIndex == -1) ? null : this.first.getValuePath(property, firstIndex),
                (secondIndex == -1) ? null : this.second.getValuePath(property, secondIndex),
                property.name,
                (firstIndex == -1) ? null : this.first.describeValue(property.firstValues.get(firstIndex)),
                (secondIndex == -1) ? null : this.second.describeValue(property.secondValues.get(secondIndex))));
    }

    private void report(Kind kind, InstancePair pair, String property, String firstDescription, String secondDescription)
    {
        report(ConcreteElementDifference.newDifference(kind, this.first.getPath(pair), this.second.getPath(pair), property, firstDescription, secondDescription));
    }

    private void report(ConcreteElementDifference difference)
    {
        this.foundDifference = true;
        this.differenceConsumer.accept(difference);
    }

    private static String describeSourceInformation(InstanceData instance)
    {
        SourceInformation sourceInfo = instance.getSourceInformation();
        return (sourceInfo == null) ? null : sourceInfo.toM4String();
    }

    private static String describeCompileStates(InstanceData instance)
    {
        // the number shows any bits that are not those of known states
        int bitSet = instance.getCompileStateBitSet();
        return bitSet + " " + Lists.mutable.withAll(CompileStateSet.fromBitSet(bitSet));
    }

    private static String describePropertyOrder(ListIterable<? extends PropertyValues> properties)
    {
        return properties.collect(PropertyValues::getPropertyName).makeString("[", ", ", "]");
    }

    private static String getNameProperty(InstanceData instance)
    {
        PropertyValues property = instance.getPropertyValues().detect(p -> M3Properties.name.equals(p.getPropertyName()));
        if ((property != null) && (property.getValues().size() == 1))
        {
            ValueOrReference value = property.getValues().get(0);
            if (value instanceof Value.StringValue)
            {
                return ((Value.StringValue) value).getValue();
            }
        }
        return null;
    }

    /**
     * The rules by which instances match, from strict to loose. By every rule, instances match only if they have the same
     * classifier, an instance that has been matched before matches only the same instance again, and values that are not
     * instances match if they are equal.
     */
    private enum MatchRule
    {
        /**
         * The instances have the same name, and the same property values apart from those that are instances.
         */
        SAME_OWN_VALUES,

        /**
         * The instances have the same name.
         */
        SAME_NAME,

        /**
         * The instances have the same classifier.
         */
        SAME_CLASSIFIER
    }

    /**
     * An instance in the first element and the instance that it matches in the second, with the values that led to them.
     */
    private static class InstancePair
    {
        private final int firstIndex;
        private final int secondIndex;
        private final PropertyPair property;
        private final int firstValueIndex;
        private final int secondValueIndex;

        private InstancePair(int firstIndex, int secondIndex, PropertyPair property, int firstValueIndex, int secondValueIndex)
        {
            this.firstIndex = firstIndex;
            this.secondIndex = secondIndex;
            this.property = property;
            this.firstValueIndex = firstValueIndex;
            this.secondValueIndex = secondValueIndex;
        }
    }

    /**
     * The values that a pair of instances have for a property.
     */
    private static class PropertyPair
    {
        private final InstancePair owner;
        private final String name;
        private final ListIterable<ValueOrReference> firstValues;
        private final ListIterable<ValueOrReference> secondValues;

        private PropertyPair(InstancePair owner, String name, ListIterable<ValueOrReference> firstValues, ListIterable<ValueOrReference> secondValues)
        {
            this.owner = owner;
            this.name = name;
            this.firstValues = firstValues;
            this.secondValues = secondValues;
        }

        private boolean hasManyValues()
        {
            return (this.firstValues.size() > 1) || (this.secondValues.size() > 1);
        }
    }

    /**
     * One of the two elements.
     */
    private static class Side
    {
        private final SerializableConcreteElement element;
        private final boolean isFirst;

        // by index of the instance on this side
        private final InstancePair[] pairs;
        private final ListIterable<?>[] ownValues;

        private Side(SerializableConcreteElement element, boolean isFirst)
        {
            this.element = element;
            this.isFirst = isFirst;
            this.pairs = new InstancePair[element.getInstanceData().size()];
            this.ownValues = new ListIterable<?>[this.pairs.length];
        }

        /**
         * Get the property values of an instance, leaving out those that are instances in the element. The values of each
         * property follow the name of the property.
         */
        private ListIterable<?> getOwnValues(int index)
        {
            if (this.ownValues[index] == null)
            {
                MutableList<Object> values = Lists.mutable.empty();
                this.element.getInstanceData(index).getPropertyValues().forEach(property ->
                {
                    values.add(property.getPropertyName());
                    values.addAllIterable(property.getValues().select(value -> getInstanceIndex(value) == -1));
                });
                this.ownValues[index] = values;
            }
            return this.ownValues[index];
        }

        /**
         * Get the index of the instance that a value refers to, or -1 if the value is not an instance in the element. A
         * reference with an index that no instance has is treated as any other value is.
         */
        private int getInstanceIndex(ValueOrReference value)
        {
            if (value instanceof Reference.InternalReference)
            {
                int index = ((Reference.InternalReference) value).getId();
                if ((index >= 0) && (index < this.pairs.length))
                {
                    return index;
                }
            }
            return -1;
        }

        private GraphPath getPath(InstancePair pair)
        {
            return newPathBuilder(pair).build();
        }

        private GraphPath getValuePath(PropertyPair property, int valueIndex)
        {
            return addEdge(newPathBuilder(property.owner), property, valueIndex).build();
        }

        private GraphPath.Builder newPathBuilder(InstancePair pair)
        {
            MutableList<InstancePair> steps = Lists.mutable.empty();
            for (InstancePair step = pair; step.property != null; step = step.property.owner)
            {
                steps.add(step);
            }
            GraphPath.Builder builder = GraphPath.builder(this.element.getPath(), false);
            steps.reverseForEach(step -> addEdge(builder, step.property, this.isFirst ? step.firstValueIndex : step.secondValueIndex));
            return builder;
        }

        private GraphPath.Builder addEdge(GraphPath.Builder builder, PropertyPair property, int valueIndex)
        {
            if (!property.hasManyValues())
            {
                // The forms do not say whether the property is to-one, but this works for any property with one value
                return builder.addToOneProperty(property.name);
            }
            String name = getUniqueName(this.isFirst ? property.firstValues : property.secondValues, valueIndex);
            return (name == null) ?
                   builder.addToManyPropertyValueAtIndex(property.name, valueIndex) :
                   builder.addToManyPropertyValueWithName(property.name, name);
        }

        private String getUniqueName(ListIterable<ValueOrReference> values, int index)
        {
            String name = getValueName(values.get(index));
            if (name != null)
            {
                for (int i = 0; i < values.size(); i++)
                {
                    // the name of an instance outside the element is not known, so it could be the same
                    if ((i != index) && ((getInstanceIndex(values.get(i)) == -1) || name.equals(getValueName(values.get(i)))))
                    {
                        return null;
                    }
                }
            }
            return name;
        }

        private String getValueName(ValueOrReference value)
        {
            int index = getInstanceIndex(value);
            return (index == -1) ? null : getNameProperty(this.element.getInstanceData(index));
        }

        private String describeValues(ListIterable<ValueOrReference> values)
        {
            MutableList<String> descriptions = values.take(MAX_DESCRIBED_VALUES).collect(this::describeValue, Lists.mutable.empty());
            if (values.size() > MAX_DESCRIBED_VALUES)
            {
                descriptions.add("and " + (values.size() - MAX_DESCRIBED_VALUES) + " more");
            }
            return descriptions.makeString("[", ", ", "]");
        }

        private String describeValue(ValueOrReference value)
        {
            if (value instanceof Reference.ExternalReference)
            {
                return "reference to " + ((Reference.ExternalReference) value).getId();
            }
            if (value instanceof Reference.InternalReference)
            {
                int index = getInstanceIndex(value);
                return (index == -1) ? ("missing instance " + ((Reference.InternalReference) value).getId()) : describeInstance(index);
            }
            if (value instanceof Value.StringValue)
            {
                return StringEscape.escape(new StringBuilder("String '"), ((Value.StringValue) value).getValue()).append('\'').toString();
            }
            String type = ((Value<?>) value).getClassifierPath();
            Object primitive = ((Value<?>) value).getValue();
            if (primitive == null)
            {
                return type;
            }
            if (primitive instanceof BigDecimal)
            {
                // this is right for a Float too, since the scale of a canonical Float is never negative
                return type + " " + NumberTools.toCanonicalPureDecimal((BigDecimal) primitive);
            }
            return type + " " + primitive;
        }

        private String describeInstance(int index)
        {
            InstanceData instance = this.element.getInstanceData(index);
            StringBuilder builder = new StringBuilder("instance ").append(index).append(" (").append(instance.getClassifierPath());
            String name = (instance.getName() == null) ? getNameProperty(instance) : instance.getName();
            if (name != null)
            {
                StringEscape.escape(builder.append(" '"), name).append('\'');
            }
            if (this.pairs[index] != null)
            {
                getPath(this.pairs[index]).writeDescription(builder.append(" at "));
            }
            return builder.append(')').toString();
        }
    }
}
