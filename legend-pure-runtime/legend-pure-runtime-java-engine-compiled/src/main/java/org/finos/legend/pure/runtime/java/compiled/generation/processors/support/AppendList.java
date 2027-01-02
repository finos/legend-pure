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

package org.finos.legend.pure.runtime.java.compiled.generation.processors.support;

import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.impl.list.mutable.AbstractMutableList;

import java.util.Collection;
import java.util.List;
import java.util.RandomAccess;

/**
 * A list whose {@link #append} returns a new list without copying the elements, so building a list by repeated
 * appending takes linear rather than quadratic time. Lists made by appending to each other share one array, and each
 * list sees only its own prefix of it. The first append to a list writes into the free slot after that prefix; a second
 * append to the same list finds the slot taken and copies. Direct modification copies first if the array may be shared,
 * so a change to one list is never visible in another.
 */
class AppendList<T> extends AbstractMutableList<T> implements RandomAccess
{
    private Buffer buffer;
    private int size;
    // Whether no other list can be using the buffer, so elements can be replaced in place
    private boolean ownsBuffer;

    private AppendList(Buffer buffer, int size)
    {
        this.buffer = buffer;
        this.size = size;
    }

    static <T> AppendList<T> concatenate(Collection<? extends T> first, Collection<? extends T> second)
    {
        Object[] firstElements = first.toArray();
        Object[] elements = new Object[firstElements.length + second.size()];
        System.arraycopy(firstElements, 0, elements, 0, firstElements.length);
        return new AppendList<T>(new Buffer(elements, firstElements.length), firstElements.length).append(second);
    }

    AppendList<T> append(Collection<? extends T> values)
    {
        return append(values.toArray());
    }

    AppendList<T> append(T value)
    {
        return append(new Object[]{value});
    }

    private AppendList<T> append(Object[] values)
    {
        int newSize = this.size + values.length;
        if (this.buffer.tryAppend(this.size, values))
        {
            this.ownsBuffer = false;
            return new AppendList<>(this.buffer, newSize);
        }
        Object[] elements = new Object[Math.max(newSize, this.size + (this.size >> 1) + 8)];
        System.arraycopy(this.buffer.elements, 0, elements, 0, this.size);
        System.arraycopy(values, 0, elements, this.size, values.length);
        return new AppendList<>(new Buffer(elements, newSize), newSize);
    }

    @Override
    public int size()
    {
        return this.size;
    }

    @Override
    @SuppressWarnings("unchecked")
    public T get(int index)
    {
        checkIndex(index, this.size);
        return (T) this.buffer.elements[index];
    }

    @Override
    public Object[] toArray()
    {
        Object[] result = new Object[this.size];
        System.arraycopy(this.buffer.elements, 0, result, 0, this.size);
        return result;
    }

    @Override
    public boolean add(T value)
    {
        appendInPlace(new Object[]{value});
        return true;
    }

    @Override
    public void add(int index, T value)
    {
        checkIndex(index, this.size + 1);
        Object[] elements = new Object[this.size + 1];
        System.arraycopy(this.buffer.elements, 0, elements, 0, index);
        elements[index] = value;
        System.arraycopy(this.buffer.elements, index, elements, index + 1, this.size - index);
        become(elements);
    }

    @Override
    public boolean addAll(Collection<? extends T> values)
    {
        Object[] added = values.toArray();
        appendInPlace(added);
        return added.length > 0;
    }

    @Override
    public boolean addAll(int index, Collection<? extends T> values)
    {
        checkIndex(index, this.size + 1);
        Object[] added = values.toArray();
        Object[] elements = new Object[this.size + added.length];
        System.arraycopy(this.buffer.elements, 0, elements, 0, index);
        System.arraycopy(added, 0, elements, index, added.length);
        System.arraycopy(this.buffer.elements, index, elements, index + added.length, this.size - index);
        become(elements);
        return added.length > 0;
    }

    @Override
    public T set(int index, T value)
    {
        T previous = get(index);
        if (!this.ownsBuffer)
        {
            become(toArray());
        }
        this.buffer.elements[index] = value;
        return previous;
    }

    @Override
    public T remove(int index)
    {
        T previous = get(index);
        Object[] elements = new Object[this.size - 1];
        System.arraycopy(this.buffer.elements, 0, elements, 0, index);
        System.arraycopy(this.buffer.elements, index + 1, elements, index, this.size - index - 1);
        become(elements);
        return previous;
    }

    @Override
    public MutableList<T> clone()
    {
        this.ownsBuffer = false;
        return new AppendList<>(this.buffer, this.size);
    }

    @Override
    public void clear()
    {
        become(new Object[0]);
    }

    private void become(Object[] elements)
    {
        this.buffer = new Buffer(elements, elements.length);
        this.size = elements.length;
        this.ownsBuffer = true;
    }

    private void appendInPlace(Object[] values)
    {
        boolean ownedBuffer = this.ownsBuffer;
        AppendList<T> appended = append(values);
        this.ownsBuffer = ownedBuffer || (appended.buffer != this.buffer);
        this.buffer = appended.buffer;
        this.size = appended.size;
    }

    private static void checkIndex(int index, int bound)
    {
        if ((index < 0) || (index >= bound))
        {
            throw new IndexOutOfBoundsException("Index: " + index + " Size: " + bound);
        }
    }

    private static class Buffer
    {
        private final Object[] elements;
        private int used;

        private Buffer(Object[] elements, int used)
        {
            this.elements = elements;
            this.used = used;
        }

        private synchronized boolean tryAppend(int expectedUsed, Object[] values)
        {
            if ((this.used != expectedUsed) || (values.length > this.elements.length - expectedUsed))
            {
                return false;
            }
            System.arraycopy(values, 0, this.elements, expectedUsed, values.length);
            this.used += values.length;
            return true;
        }
    }
}
