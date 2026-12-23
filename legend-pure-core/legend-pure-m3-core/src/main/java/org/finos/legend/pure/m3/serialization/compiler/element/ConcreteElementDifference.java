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

import org.finos.legend.pure.m3.navigation.graph.GraphPath;

import java.util.Objects;

/**
 * A difference that {@link ConcreteElementComparer} has found between two concrete elements.
 */
public final class ConcreteElementDifference
{
    public enum Kind
    {
        /**
         * The elements have different paths.
         */
        ELEMENT_PATH("element path"),

        /**
         * The elements have different versions of reference ids.
         */
        REFERENCE_ID_VERSION("reference id version"),

        /**
         * The elements have different classifiers. Other instances with different classifiers do not match, so they are
         * different values of the property that leads to them.
         */
        CLASSIFIER("classifier"),

        /**
         * An instance has different names.
         */
        NAME("name"),

        /**
         * An instance has different source information.
         */
        SOURCE_INFORMATION("source information"),

        /**
         * An instance has different reference ids.
         */
        REFERENCE_ID("reference id"),

        /**
         * An instance has different compile states.
         */
        COMPILE_STATES("compile states"),

        /**
         * An instance has a property on one side only.
         */
        PROPERTY("property"),

        /**
         * A property has different source types.
         */
        PROPERTY_SOURCE_TYPE("source type of property"),

        /**
         * An instance has its properties in different orders.
         */
        PROPERTY_ORDER("property order"),

        /**
         * A property has different values, or a value on one side only.
         */
        VALUE("value"),

        /**
         * Everything that the elements lead to is the same, but their lists of instances are not: they have instances in
         * different orders, or different instances that the elements do not lead to. The difference is in the first place
         * where the lists differ.
         */
        INSTANCE_LIST("instance list"),

        /**
         * An instance has a back reference on one side only.
         */
        BACK_REFERENCE("back reference");

        private final String description;

        Kind(String description)
        {
            this.description = description;
        }
    }

    private final Kind kind;
    private final GraphPath firstPath;
    private final GraphPath secondPath;
    private final String instanceReferenceId;
    private final String property;
    private final String first;
    private final String second;

    private ConcreteElementDifference(Kind kind, GraphPath firstPath, GraphPath secondPath, String instanceReferenceId, String property, String first, String second)
    {
        this.kind = Objects.requireNonNull(kind);
        this.firstPath = firstPath;
        this.secondPath = secondPath;
        this.instanceReferenceId = instanceReferenceId;
        this.property = property;
        this.first = first;
        this.second = second;
    }

    /**
     * Get the kind of difference.
     *
     * @return kind of difference
     */
    public Kind getKind()
    {
        return this.kind;
    }

    /**
     * Get the path in the first element to the difference: the path of the value if the kind is {@link Kind#VALUE}, and
     * otherwise the path of the instance. The same thing can have another path in the second element, for example if a
     * value has been added before it. This is null if only the second element has the value, and for back references.
     *
     * @return path in the first element or null
     */
    public GraphPath getFirstPath()
    {
        return this.firstPath;
    }

    /**
     * Get the path in the second element to the difference. This is null if only the first element has the value, and for
     * back references.
     *
     * @return path in the second element or null
     * @see #getFirstPath
     */
    public GraphPath getSecondPath()
    {
        return this.secondPath;
    }

    /**
     * Get the reference id of the instance that has the back reference. This is null for every other kind of difference.
     *
     * @return instance reference id or null
     */
    public String getInstanceReferenceId()
    {
        return this.instanceReferenceId;
    }

    /**
     * Get the name of the property, if the difference is in a property or in its values.
     *
     * @return property name or null
     */
    public String getProperty()
    {
        return this.property;
    }

    /**
     * Get a description of what the first element has. This is null if it has nothing.
     *
     * @return description of what the first element has or null
     */
    public String getFirst()
    {
        return this.first;
    }

    /**
     * Get a description of what the second element has. This is null if it has nothing.
     *
     * @return description of what the second element has or null
     */
    public String getSecond()
    {
        return this.second;
    }

    @Override
    public String toString()
    {
        StringBuilder builder = new StringBuilder();
        if (this.instanceReferenceId != null)
        {
            builder.append(this.instanceReferenceId);
        }
        else if (this.firstPath == null)
        {
            this.secondPath.writeDescription(builder);
        }
        else
        {
            this.firstPath.writeDescription(builder);
            if ((this.secondPath != null) && !this.firstPath.equals(this.secondPath))
            {
                this.secondPath.writeDescription(builder.append(" (second: ")).append(')');
            }
        }
        builder.append(": ").append(this.kind.description);
        if ((this.property != null) && (this.kind != Kind.VALUE))
        {
            // the path of a value already has the property
            builder.append(' ').append(this.property);
        }
        if (this.second == null)
        {
            return builder.append(" only in first: ").append(this.first).toString();
        }
        if (this.first == null)
        {
            return builder.append(" only in second: ").append(this.second).toString();
        }
        return builder.append(": first ").append(this.first).append(", second ").append(this.second).toString();
    }

    static ConcreteElementDifference newDifference(Kind kind, GraphPath firstPath, GraphPath secondPath, String property, String first, String second)
    {
        return new ConcreteElementDifference(kind, firstPath, secondPath, null, property, first, second);
    }

    static ConcreteElementDifference newBackReferenceDifference(String instanceReferenceId, String first, String second)
    {
        return new ConcreteElementDifference(Kind.BACK_REFERENCE, null, null, instanceReferenceId, null, first, second);
    }
}
