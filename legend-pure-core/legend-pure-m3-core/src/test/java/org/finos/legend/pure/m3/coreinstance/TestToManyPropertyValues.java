// Copyright 2027 Goldman Sachs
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
import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.impl.list.Interval;
import org.finos.legend.pure.m3.coreinstance.BaseCoreInstance.ToManyPropertyValues;
import org.finos.legend.pure.m4.ModelRepository;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.finos.legend.pure.m4.coreinstance.indexing.IndexSpecification;
import org.junit.Assert;
import org.junit.Test;

import java.util.Random;

public class TestToManyPropertyValues
{
    private static final IndexSpecification<String> FIRST_LETTER = new IndexSpecification<String>()
    {
        @Override
        public String getIndexKey(CoreInstance value)
        {
            return value.getName().substring(0, 1);
        }
    };

    private final ModelRepository repository = new ModelRepository();

    @Test
    public void testRemoveAll()
    {
        MutableList<CoreInstance> instances = newInstances(1000);
        ToManyPropertyValues<CoreInstance> values = BaseCoreInstance.newToManyPropertyValues(instances);
        int expectedSize = instances.size();
        for (CoreInstance instance : instances.toReversed())
        {
            values.removeValue(instance);
            values.removeValue(instance);
            Assert.assertEquals(--expectedSize, values.size());
        }
        Assert.assertEquals(Lists.fixedSize.empty(), values.getValues());

        values.addValue(instances.get(3));
        Assert.assertEquals(Lists.fixedSize.with(instances.get(3)), values.getValues());
    }

    @Test
    public void testRemovesFirstOccurrence()
    {
        MutableList<CoreInstance> instances = newInstances(300);
        MutableList<CoreInstance> expected = Lists.mutable.withAll(instances).withAll(instances);
        ToManyPropertyValues<CoreInstance> values = BaseCoreInstance.newToManyPropertyValues(expected);
        for (CoreInstance instance : instances.subList(0, 100))
        {
            expected.remove(instance);
            values.removeValue(instance);
        }

        // adding a value back after it was removed must put it at the end
        CoreInstance last = instances.get(99);
        expected.remove(last);
        values.removeValue(last);
        expected.add(last);
        values.addValue(last);
        Assert.assertEquals(expected, values.getValues());
    }

    @Test
    public void testCopyIsIndependent()
    {
        MutableList<CoreInstance> instances = newInstances(300);
        ToManyPropertyValues<CoreInstance> values = BaseCoreInstance.newToManyPropertyValues(instances);
        instances.subList(0, 50).forEach(values::removeValue);
        ToManyPropertyValues<CoreInstance> copy = values.copy();
        instances.subList(50, 100).forEach(copy::removeValue);
        Assert.assertEquals(instances.subList(50, 300), values.getValues());
        Assert.assertEquals(instances.subList(100, 300), copy.getValues());
    }

    @Test
    public void testSameAsListForRandomOperations()
    {
        MutableList<CoreInstance> instances = newInstances(400);
        for (int seed = 0; seed < 200; seed++)
        {
            Random random = new Random(seed);
            MutableList<CoreInstance> expected = Interval.oneTo(1 + random.nextInt(600)).collect(i -> instances.get(random.nextInt(400)), Lists.mutable.empty());
            ToManyPropertyValues<CoreInstance> values = BaseCoreInstance.newToManyPropertyValues(expected);
            int readOneIn = 10 + random.nextInt(500);
            for (int step = 0; step < 1500; step++)
            {
                String message = "seed " + seed + ", step " + step;
                CoreInstance instance = instances.get(random.nextInt(400));
                if (random.nextInt(readOneIn) == 0)
                {
                    applyRareOperation(random, instances, instance, expected, values, message);
                }
                else if (random.nextInt(4) == 0)
                {
                    expected.add(instance);
                    values.addValue(instance);
                }
                else
                {
                    expected.remove(instance);
                    values.removeValue(instance);
                }
                Assert.assertEquals(message, expected.size(), values.size());
            }
            Assert.assertEquals("seed " + seed, expected, values.getValues());
        }
    }

    private static void applyRareOperation(Random random, MutableList<CoreInstance> instances, CoreInstance instance, MutableList<CoreInstance> expected, ToManyPropertyValues<CoreInstance> values, String message)
    {
        int start = random.nextInt(390);
        switch (random.nextInt(5))
        {
            case 0:
            {
                Assert.assertEquals(message, expected, values.getValues());
                break;
            }
            case 1:
            {
                ListIterable<CoreInstance> actual = values.getValuesByIndex(FIRST_LETTER, "b");
                Assert.assertEquals(message, expected.select(v -> v.getName().startsWith("b")).toBag(), actual.toBag());
                break;
            }
            case 2:
            {
                expected.addAll(instances.subList(start, start + 10));
                values.addValues(instances.subList(start, start + 10));
                break;
            }
            case 3:
            {
                expected.removeAll(instances.subList(start, start + 10));
                values.removeValues(instances.subList(start, start + 10));
                break;
            }
            default:
            {
                if (expected.notEmpty())
                {
                    int offset = random.nextInt(expected.size());
                    expected.set(offset, instance);
                    values.setValue(offset, instance);
                }
            }
        }
    }

    private MutableList<CoreInstance> newInstances(int count)
    {
        CoreInstance classifier = this.repository.getOrCreateTopLevel("TestClass", null);
        return Interval.zeroTo(count - 1).collect(i -> this.repository.newCoreInstance((char) ('a' + (i % 5)) + "_" + i, classifier, null), Lists.mutable.empty());
    }
}
