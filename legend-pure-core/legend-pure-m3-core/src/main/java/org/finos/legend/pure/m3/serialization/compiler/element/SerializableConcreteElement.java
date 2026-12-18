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

import org.eclipse.collections.api.list.ImmutableList;

import java.util.Objects;

/**
 * The serializable form of a concrete element: the element as data, in the form in which it is serialized. Despite its
 * name, this is not a kind of element, and it is not part of a compiled graph. It holds the data of each instance in
 * the element, in which a property value is a primitive value, the index of another instance in the element, or the
 * reference id of an instance outside it.
 * <p>
 * Deserializing an element gives this form, whatever version of {@link ConcreteElementSerializerExtension} serialized
 * it, and an {@link ElementBuilder} builds the element from it. The form has no version of its own. Forms are equal if
 * they have the same content, and they compare reference ids as strings, so forms with different reference id versions
 * are never equal.
 */
public class SerializableConcreteElement
{
    private final String path;
    private final int referenceIdVersion;
    private final ImmutableList<InstanceData> instanceData;

    private SerializableConcreteElement(String path, int referenceIdVersion, ImmutableList<InstanceData> instanceData)
    {
        this.path = Objects.requireNonNull(path);
        this.referenceIdVersion = referenceIdVersion;
        this.instanceData = Objects.requireNonNull(instanceData);
        if (this.instanceData.isEmpty())
        {
            throw new IllegalArgumentException("instance data may not be empty");
        }
    }

    /**
     * Get the package path of the concrete element.
     *
     * @return concrete element package path
     */
    public String getPath()
    {
        return this.path;
    }

    /**
     * Get the version of the reference ids in this form.
     *
     * @return reference id version
     */
    public int getReferenceIdVersion()
    {
        return this.referenceIdVersion;
    }

    /**
     * Get the instance data for all instances in the element, including the concrete element itself and all component
     * instances. The concrete element itself will always be first in the list. (As a consequence, the list will never be
     * empty.)
     *
     * @return instance data
     */
    public ImmutableList<InstanceData> getInstanceData()
    {
        return this.instanceData;
    }

    /**
     * Get the instance data at the given index. This index is also its id as an internal instance.
     *
     * @param index instance data index
     * @return instance data at index
     */
    public InstanceData getInstanceData(int index)
    {
        return this.instanceData.get(index);
    }

    /**
     * Get the instance data for the concrete element itself. This is equivalent to {@code getInstanceData(0)}.
     *
     * @return concrete element instance data
     */
    public InstanceData getConcreteElementData()
    {
        return getInstanceData(0);
    }

    @Override
    public boolean equals(Object other)
    {
        if (this == other)
        {
            return true;
        }
        if (!(other instanceof SerializableConcreteElement))
        {
            return false;
        }
        SerializableConcreteElement that = (SerializableConcreteElement) other;
        return (this.referenceIdVersion == that.referenceIdVersion) &&
                this.path.equals(that.path) &&
                this.instanceData.equals(that.instanceData);
    }

    @Override
    public int hashCode()
    {
        return (31 * getPath().hashCode()) + Integer.hashCode(getReferenceIdVersion());
    }

    @Override
    public String toString()
    {
        StringBuilder builder = new StringBuilder(getClass().getSimpleName())
                .append("{path=").append(this.path)
                .append(" referenceIdVersion=").append(this.referenceIdVersion)
                .append(" instances=[");
        this.instanceData.forEach(id -> id.appendString(builder).append(", "));
        builder.setLength(builder.length() - 2);
        return builder.append("]}").toString();
    }

    public static SerializableConcreteElement newSerializableConcreteElement(String path, int referenceIdVersion, ImmutableList<InstanceData> instanceData)
    {
        return new SerializableConcreteElement(path, referenceIdVersion, instanceData);
    }
}
