// Copyright 2020 Goldman Sachs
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

package org.finos.legend.pure.m3.coreinstance;

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.list.ImmutableList;
import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.map.MutableMap;
import org.eclipse.collections.impl.map.mutable.primitive.ObjectIntHashMap;
import org.eclipse.collections.impl.utility.Iterate;
import org.finos.legend.pure.m4.ModelRepository;
import org.finos.legend.pure.m4.coreinstance.AbstractCoreInstance;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.finos.legend.pure.m4.coreinstance.CoreInstanceWithStandardPrinting;
import org.finos.legend.pure.m4.coreinstance.SourceInformation;
import org.finos.legend.pure.m4.coreinstance.indexing.IDConflictException;
import org.finos.legend.pure.m4.coreinstance.indexing.IDIndex;
import org.finos.legend.pure.m4.coreinstance.indexing.Index;
import org.finos.legend.pure.m4.coreinstance.indexing.IndexSpecification;

import java.util.Objects;
import java.util.function.Supplier;

public abstract class BaseCoreInstance extends AbstractCoreInstance implements CoreInstanceWithStandardPrinting
{
    private final int internalSyntheticId;

    private String name;
    private final ModelRepository repository;
    private SourceInformation sourceInformation;
    private CoreInstance classifier;
    private final boolean persistent;

    public BaseCoreInstance(String name, SourceInformation sourceInformation, CoreInstance classifier, int internalSyntheticId, ModelRepository repository, boolean persistent)
    {
        this.name = name;
        this.classifier = classifier;
        this.repository = repository;
        this.internalSyntheticId = internalSyntheticId;
        this.sourceInformation = sourceInformation;
        this.persistent = persistent;
    }

    @Override
    public int getSyntheticId()
    {
        return this.internalSyntheticId;
    }

    @Override
    public ModelRepository getRepository()
    {
        return this.repository;
    }

    @Override
    public CoreInstance getClassifier()
    {
        return this.classifier;
    }

    @Override
    public void setClassifier(CoreInstance classifier)
    {
        this.classifier = classifier;
    }

    @Override
    public String getName()
    {
        return this.name;
    }

    @Override
    public void setName(String name)
    {
        this.name = name;
    }

    @Override
    public SourceInformation getSourceInformation()
    {
        return this.sourceInformation;
    }

    @Override
    public void setSourceInformation(SourceInformation sourceInformation)
    {
        this.sourceInformation = sourceInformation;
    }

    @Override
    public boolean isPersistent()
    {
        return this.persistent;
    }

    @Override
    public void addKeyWithEmptyList(ListIterable<String> key)
    {
        setKeyValues(key, Lists.immutable.empty());
    }

    protected <V extends CoreInstance> ListIterable<V> getValuesFromToOnePropertyValue(V value)
    {
        return (value == null) ? Lists.immutable.empty() : Lists.immutable.with(value);
    }

    protected <V extends CoreInstance, K> V getValueByIDIndexFromToOnePropertyValue(V value, IndexSpecification<K> indexSpec, K keyInIndex)
    {
        return (value != null) && Objects.equals(keyInIndex, indexSpec.getIndexKey(value)) ? value : null;
    }

    protected <V extends CoreInstance, K> ListIterable<V> getValuesByIndexFromToOnePropertyValue(V value, IndexSpecification<K> indexSpec, K keyInIndex)
    {
        return (value != null) && Objects.equals(keyInIndex, indexSpec.getIndexKey(value)) ? Lists.immutable.with(value) : null;
    }

    protected <V extends CoreInstance> V getOneValueFromToManyPropertyValues(String keyName, ToManyPropertyValues<V> values)
    {
        if (values == null)
        {
            return null;
        }

        ListIterable<V> valuesList = values.getValues();
        int size = valuesList.size();
        switch (size)
        {
            case 0:
            {
                return null;
            }
            case 1:
            {
                return valuesList.get(0);
            }
            default:
            {
                StringBuilder builder = new StringBuilder(128);
                builder.append("More than one (").append(size).append(") result is returned for the key '").append(keyName).append("' in CoreInstance:\n\n");
                print(builder, "   ", 0);
                if (size <= 100)
                {
                    builder.append("\n\nValues:\n\n");
                    values.getValues().forEach(v -> v.print(builder.append("\n"), "", 0));
                }
                throw new RuntimeException(builder.toString());
            }
        }
    }

    protected <V extends CoreInstance> ListIterable<V> getValuesFromToManyPropertyValues(ToManyPropertyValues<V> values)
    {
        return (values == null) ? Lists.immutable.empty() : values.getValues();
    }

    protected <V extends CoreInstance, K> V getValueByIDIndexFromToManyPropertyValues(String keyName, ToManyPropertyValues<V> values, IndexSpecification<K> indexSpec, K keyInIndex)
    {
        try
        {
            return (values == null) ? null : values.getValueByIDIndex(indexSpec, keyInIndex);
        }
        catch (IDConflictException e)
        {
            StringBuilder message = new StringBuilder("Invalid ID index for property '").append(keyName).append("' on ").append(this);
            if (this.sourceInformation != null)
            {
                this.sourceInformation.appendMessage(message.append(" (")).append(')');
            }
            message.append(": multiple values for id ").append(e.getId());
            throw new RuntimeException(message.toString(), e);
        }
    }

    protected <V extends CoreInstance, K> ListIterable<V> getValuesByIndexFromToManyPropertyValues(ToManyPropertyValues<V> values, IndexSpecification<K> indexSpec, K keyInIndex)
    {
        return (values == null) ? Lists.immutable.empty() : values.getValuesByIndex(indexSpec, keyInIndex);
    }

    @Override
    public String toString()
    {
        return this.name + "(" + this.internalSyntheticId + ") instanceOf " + ((getClassifier() == null) ? null : getClassifier().getName());
    }

    @Override
    public void printFull(Appendable appendable, String tab)
    {
        CoreInstanceWithStandardPrinting.super.printFull(appendable, tab);
    }

    @Override
    public void print(Appendable appendable, String tab, int max)
    {
        CoreInstanceWithStandardPrinting.super.print(appendable, tab, max);
    }

    @Override
    public void printWithoutDebug(Appendable appendable, String tab, int max)
    {
        CoreInstanceWithStandardPrinting.super.printWithoutDebug(appendable, tab, max);
    }

    protected static <V extends CoreInstance> ToManyPropertyValues<V> newToManyPropertyValues()
    {
        return newToManyPropertyValues(Lists.immutable.empty());
    }

    protected static <V extends CoreInstance> ToManyPropertyValues<V> newToManyPropertyValues(V value)
    {
        return newToManyPropertyValues(Lists.immutable.with(value));
    }

    protected static <V extends CoreInstance> ToManyPropertyValues<V> newToManyPropertyValues(Iterable<? extends V> values)
    {
        return new ToManyPropertyValues<>(Lists.immutable.withAll(values));
    }

    protected static class ToManyPropertyValues<V extends CoreInstance>
    {
        private static final int MAX_NON_INDEXING_SIZE = 10;
        private static final int MIN_INDEXING_SIZE = 6;
        private static final int MIN_DEFERRED_REMOVAL_SIZE = 100;

        private ListIterable<V> values;
        private Indexes<V> indexes;
        // When this is non-null, values is a MutableList which may still contain removed values
        private Removals<V> removals;

        private ToManyPropertyValues(ImmutableList<V> values)
        {
            this.values = values;
        }

        public int size()
        {
            ListIterable<V> localValues = this.values;
            if (localValues instanceof MutableList<?>)
            {
                synchronized (this)
                {
                    return currentSize();
                }
            }
            return localValues.size();
        }

        private int currentSize()
        {
            return (this.removals == null) ? this.values.size() : (this.values.size() - this.removals.getDeferredCount());
        }

        public ListIterable<V> getValues() //NOSONAR
        {
            ListIterable<V> localValues = this.values;
            if (localValues instanceof MutableList<?>)
            {
                synchronized (this)
                {
                    if (this.values instanceof MutableList<?>)
                    {
                        this.values = applyRemovals().toImmutable();
                    }
                    localValues = this.values;
                }
            }
            return localValues;
        }

        public <K> V getValueByIDIndex(IndexSpecification<K> indexSpec, K key) throws IDConflictException
        {
            synchronized (this)
            {
                if (this.indexes == null)
                {
                    if (!shouldBuildIndexes())
                    {
                        return getValueByIDIndex_small(indexSpec, key);
                    }
                    this.indexes = new Indexes<>();
                }
                return this.indexes.getValueByIDIndex(indexSpec, key, this::applyRemovals);
            }
        }

        private <K> V getValueByIDIndex_small(IndexSpecification<K> indexSpec, K key) throws IDConflictException
        {
            V result = null;
            for (V value : applyRemovals())
            {
                if (key.equals(indexSpec.getIndexKey(value)))
                {
                    if (result != null)
                    {
                        throw new IDConflictException(key);
                    }
                    result = value;
                }
            }
            return result;
        }

        public <K> ListIterable<V> getValuesByIndex(IndexSpecification<K> indexSpec, K key)
        {
            synchronized (this)
            {
                if (this.indexes == null)
                {
                    if (!shouldBuildIndexes())
                    {
                        return getValuesByIndex_small(indexSpec, key);
                    }
                    this.indexes = new Indexes<>();
                }
                return this.indexes.getValuesByIndex(indexSpec, key, this::applyRemovals);
            }
        }

        private <K> ListIterable<V> getValuesByIndex_small(IndexSpecification<K> indexSpec, K key)
        {
            return applyRemovals().select(v -> key.equals(indexSpec.getIndexKey(v)), Lists.mutable.empty());
        }

        public void setValues(Iterable<? extends V> values)
        {
            synchronized (this)
            {
                this.values = Lists.immutable.withAll(values);
                this.removals = null;
                this.indexes = null;
            }
        }

        public void setValue(int offset, V value)
        {
            synchronized (this)
            {
                V oldValue = applyRemovals().get(offset);
                if (!Objects.equals(oldValue, value))
                {
                    mutableValues().set(offset, value);
                    if (this.indexes != null)
                    {
                        this.indexes.replaceValue(oldValue, value);
                    }
                }
            }
        }

        public void addValue(V value)
        {
            synchronized (this)
            {
                if (currentSize() == 0)
                {
                    this.values = Lists.immutable.with(value);
                    this.removals = null;
                }
                else
                {
                    mutableValues().add(value);
                    if (this.removals != null)
                    {
                        this.removals.added(value);
                    }
                }
                if (this.indexes != null)
                {
                    this.indexes.addValue(value);
                }
            }
        }

        public void addValues(Iterable<? extends V> values)
        {
            if (Iterate.notEmpty(values))
            {
                synchronized (this)
                {
                    if (applyRemovals().isEmpty())
                    {
                        this.values = Lists.mutable.withAll(values);
                    }
                    else
                    {
                        mutableValues().addAllIterable(values);
                    }
                    if (this.indexes != null)
                    {
                        this.indexes.addValues(values);
                    }
                }
            }
        }

        public void removeValue(V value)
        {
            synchronized (this)
            {
                if (removeFromValues(value) && (this.indexes != null))
                {
                    if (shouldDropIndexes())
                    {
                        this.indexes = null;
                    }
                    else
                    {
                        this.indexes.removeValue(value);
                    }
                }
            }
        }

        private boolean removeFromValues(V value)
        {
            if ((this.removals != null) && this.removals.isDeferring())
            {
                return this.removals.tryDefer(value);
            }

            int index = this.values.indexOf(value);
            if (index < 0)
            {
                return false;
            }
            mutableValues().remove(index);
            if (this.values.size() < MIN_DEFERRED_REMOVAL_SIZE)
            {
                this.removals = null;
            }
            else
            {
                if (this.removals == null)
                {
                    this.removals = new Removals<>();
                }
                this.removals.removedDirectly(this.values);
            }
            return true;
        }

        private MutableList<V> mutableValues()
        {
            if (!(this.values instanceof MutableList<?>))
            {
                this.values = this.values.toList();
            }
            return (MutableList<V>) this.values;
        }

        private ListIterable<V> applyRemovals()
        {
            if (this.removals != null)
            {
                this.values = this.removals.apply(this.values);
                this.removals = null;
            }
            return this.values;
        }

        public void removeValues(Iterable<? extends V> values)
        {
            if (Iterate.notEmpty(values))
            {
                synchronized (this)
                {
                    if (applyRemovals().notEmpty())
                    {
                        boolean removed = mutableValues().removeAllIterable(values);
                        if (removed)
                        {
                            if (this.indexes != null)
                            {
                                if (shouldDropIndexes())
                                {
                                    this.indexes = null;
                                }
                                else
                                {
                                    this.indexes.removeValues(values);
                                }
                            }
                        }
                    }
                }
            }
        }

        public ToManyPropertyValues<V> copy()
        {
            return new ToManyPropertyValues<>(getValues().toImmutable());
        }

        private boolean shouldBuildIndexes()
        {
            return currentSize() > MAX_NON_INDEXING_SIZE;
        }

        private boolean shouldDropIndexes()
        {
            return currentSize() < MIN_INDEXING_SIZE;
        }
    }

    /**
     * Makes a long run of removals from a large list cheap. Removing one value means searching the list, so after a few
     * removals with no read in between, further ones are only counted, and the list is rewritten once when it is next
     * read. The result is the same as removing the first occurrence of each value in turn.
     */
    private static class Removals<V>
    {
        private static final int MAX_DIRECT_REMOVALS = 16;

        private int directCount = 0;
        private int deferredCount = 0;
        private ObjectIntHashMap<V> remaining;
        private ObjectIntHashMap<V> deferred;

        boolean isDeferring()
        {
            return this.remaining != null;
        }

        int getDeferredCount()
        {
            return this.deferredCount;
        }

        void removedDirectly(ListIterable<V> values)
        {
            if (++this.directCount >= MAX_DIRECT_REMOVALS)
            {
                ObjectIntHashMap<V> counts = new ObjectIntHashMap<>(values.size());
                values.forEach(v -> counts.addToValue(v, 1));
                this.remaining = counts;
                this.deferred = new ObjectIntHashMap<>();
            }
        }

        boolean tryDefer(V value)
        {
            if (this.remaining.get(value) == 0)
            {
                return false;
            }
            this.remaining.addToValue(value, -1);
            this.deferred.addToValue(value, 1);
            this.deferredCount++;
            return true;
        }

        void added(V value)
        {
            if (this.remaining != null)
            {
                this.remaining.addToValue(value, 1);
            }
        }

        ListIterable<V> apply(ListIterable<V> values)
        {
            if (this.deferredCount == 0)
            {
                return values;
            }
            MutableList<V> result = Lists.mutable.ofInitialCapacity(values.size() - this.deferredCount);
            values.forEach(v ->
            {
                if (this.deferred.get(v) > 0)
                {
                    this.deferred.addToValue(v, -1);
                }
                else
                {
                    result.add(v);
                }
            });
            return result;
        }
    }

    private static class Indexes<V extends CoreInstance>
    {
        private MutableMap<IndexSpecification<?>, IDIndex<?, V>> idIndexes;
        private MutableMap<IndexSpecification<?>, Index<?, V>> indexes;

        <K> V getValueByIDIndex(IndexSpecification<K> indexSpec, K key, Supplier<? extends ListIterable<V>> values) throws IDConflictException
        {
            if (this.idIndexes == null)
            {
                this.idIndexes = Maps.mutable.empty();
            }
            IDIndex<?, V> idIndex = this.idIndexes.get(indexSpec);
            if (idIndex == null)
            {
                idIndex = IDIndex.newIDIndex(indexSpec, values.get());
                this.idIndexes.put(indexSpec, idIndex);
            }
            return idIndex.get(key);
        }

        <K> ListIterable<V> getValuesByIndex(IndexSpecification<K> indexSpec, K key, Supplier<? extends ListIterable<V>> values)
        {
            if (this.indexes == null)
            {
                this.indexes = Maps.mutable.empty();
            }
            Index<?, V> index = this.indexes.getIfAbsentPut(indexSpec, () -> Index.newIndex(indexSpec, values.get()));
            // TODO consider whether we should do this
            return index.get(key).toImmutable();
        }

        void addValue(V value)
        {
            if (this.idIndexes != null)
            {
                this.idIndexes.removeIf((key, idIndex) -> !idIndex.tryAdd(value));
            }
            if (this.indexes != null)
            {
                this.indexes.forEachValue(index -> index.add(value));
            }
        }

        void addValues(Iterable<? extends V> values)
        {
            if (this.idIndexes != null)
            {
                this.idIndexes.removeIf((key, idIndex) -> !idIndex.tryAdd(values));
            }
            if (this.indexes != null)
            {
                this.indexes.forEachValue(index -> index.add(values));
            }
        }

        void removeValue(V value)
        {
            if (this.idIndexes != null)
            {
                this.idIndexes.forEachValue(idIndex -> idIndex.remove(value));
            }
            if (this.indexes != null)
            {
                this.indexes.forEachValue(index -> index.remove(value));
            }
        }

        void removeValues(Iterable<? extends V> values)
        {
            if (this.idIndexes != null)
            {
                this.idIndexes.forEachValue(idIndex -> idIndex.remove(values));
            }
            if (this.indexes != null)
            {
                this.indexes.forEachValue(index -> index.remove(values));
            }
        }

        void replaceValue(V oldValue, V newValue)
        {
            if (this.idIndexes != null)
            {
                this.idIndexes.removeIf((key, idIndex) ->
                {
                    idIndex.remove(oldValue);
                    return !idIndex.tryAdd(newValue);
                });
            }
            if (this.indexes != null)
            {
                this.indexes.forEachValue(index ->
                {
                    index.remove(oldValue);
                    index.add(newValue);
                });
            }
        }
    }
}
