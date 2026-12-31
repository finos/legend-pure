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

import org.eclipse.collections.api.RichIterable;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.MutableList;
import org.junit.Assert;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class TestAppendList
{
    @Test
    public void testAppendingTwiceToTheSameList()
    {
        AppendList<Integer> base = AppendList.concatenate(Lists.mutable.with(1), Lists.mutable.with(2));
        AppendList<Integer> grown = base.append(3);
        AppendList<Integer> first = grown.append(4);
        AppendList<Integer> second = grown.append(5);
        Assert.assertEquals(Lists.mutable.with(1, 2), base);
        Assert.assertEquals(Lists.mutable.with(1, 2, 3), grown);
        Assert.assertEquals(Lists.mutable.with(1, 2, 3, 4), first);
        Assert.assertEquals(Lists.mutable.with(1, 2, 3, 5), second);
    }

    @Test
    public void testAppendingAListToItself()
    {
        AppendList<Integer> list = AppendList.concatenate(Lists.mutable.with(1), Lists.mutable.with(2));
        Assert.assertEquals(Lists.mutable.with(1, 2, 1, 2), list.append(list));
        Assert.assertTrue(list.addAll(list));
        Assert.assertEquals(Lists.mutable.with(1, 2, 1, 2), list);
    }

    /**
     * Apply random operations to many related lists, and check every list against an independent copy after each one.
     */
    @Test
    public void testAgainstIndependentCopies()
    {
        for (int seed = 0; seed < 100; seed++)
        {
            Random random = new Random(seed);
            List<MutableList<Integer>> actual = new ArrayList<>();
            List<List<Integer>> expected = new ArrayList<>();
            actual.add(AppendList.concatenate(Lists.mutable.empty(), Lists.mutable.with(0)));
            expected.add(new ArrayList<>(Lists.mutable.with(0)));
            for (int step = 1; step < 100; step++)
            {
                int i = random.nextInt(actual.size());
                Integer value = step;
                MutableList<Integer> list = actual.get(i);
                List<Integer> model = expected.get(i);
                int index = random.nextInt(model.size() + 1);
                switch (random.nextInt(14))
                {
                    case 0:
                    {
                        list.add(value);
                        model.add(value);
                        break;
                    }
                    case 1:
                    {
                        list.add(index, value);
                        model.add(index, value);
                        break;
                    }
                    case 2:
                    {
                        list.addAll(index, Lists.mutable.with(value, -value));
                        model.addAll(index, Lists.mutable.with(value, -value));
                        break;
                    }
                    case 3:
                    {
                        if (index < model.size())
                        {
                            Assert.assertEquals(model.set(index, value), list.set(index, value));
                        }
                        break;
                    }
                    case 4:
                    {
                        if (index < model.size())
                        {
                            Assert.assertEquals(model.remove(index), list.remove(index));
                        }
                        break;
                    }
                    case 5:
                    {
                        if (index == 0)
                        {
                            list.clear();
                            model.clear();
                        }
                        break;
                    }
                    case 6:
                    {
                        actual.add(list.clone());
                        expected.add(new ArrayList<>(model));
                        break;
                    }
                    case 7:
                    {
                        list.sortThis();
                        Collections.sort(model);
                        break;
                    }
                    case 8:
                    {
                        list.reverseThis();
                        Collections.reverse(model);
                        break;
                    }
                    default:
                    {
                        actual.add(((AppendList<Integer>) list).append(value));
                        List<Integer> copy = new ArrayList<>(model);
                        copy.add(value);
                        expected.add(copy);
                    }
                }
                for (int j = 0; j < actual.size(); j++)
                {
                    Assert.assertEquals("seed " + seed + " step " + step, expected.get(j), new ArrayList<>(actual.get(j)));
                    Assert.assertEquals("seed " + seed + " step " + step, expected.get(j), actual.get(j));
                }
            }
        }
    }

    @Test
    public void testAppendingToOneListFromManyThreads() throws Exception
    {
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try
        {
            for (int round = 0; round < 500; round++)
            {
                AppendList<Integer> base = AppendList.concatenate(Lists.mutable.with(-2), Lists.mutable.with(-1)).append(0);
                List<Future<AppendList<Integer>>> results = new ArrayList<>();
                for (int thread = 1; thread <= 4; thread++)
                {
                    Integer value = thread;
                    results.add(executor.submit(() -> base.append(value).append(value * 10)));
                }
                for (int thread = 1; thread <= 4; thread++)
                {
                    Assert.assertEquals(Lists.mutable.with(-2, -1, 0, thread, thread * 10), results.get(thread - 1).get());
                }
                Assert.assertEquals(Lists.mutable.with(-2, -1, 0), base);
            }
        }
        finally
        {
            executor.shutdownNow();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testConcatenateAndAdd()
    {
        RichIterable<Object> list = (RichIterable<Object>) CompiledSupport.concatenate(1L, Lists.immutable.with(2L, 3L));
        Assert.assertEquals(Lists.mutable.with(1L, 2L, 3L), list);
        Assert.assertEquals(Lists.mutable.with(1L, 2L, 3L, 4L), CompiledSupport.concatenate(list, 4L));
        Assert.assertEquals(Lists.mutable.with(1L, 2L, 3L, 5L), CompiledSupport.add(list, 5L));
        Assert.assertEquals(Lists.mutable.with(1L, 2L, 3L), list);
        Assert.assertEquals(Lists.mutable.with(6L), CompiledSupport.add(null, 6L));
    }
}
