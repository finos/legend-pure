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

package org.finos.legend.pure.m3.serialization.compiler.strings.v2;

import org.finos.legend.pure.m3.serialization.compiler.strings.AbstractTestStringIndexer;
import org.finos.legend.pure.m3.serialization.compiler.strings.StringIndexerExtension;
import org.junit.Assert;
import org.junit.Test;

public class TestStringIndexerV2 extends AbstractTestStringIndexer
{
    // There are 86 special strings, one fewer than in version 3, so each limit on the strings in a table is one higher

    @Test
    public void testOneAndTwoByteStringIds()
    {
        testStringIds(169, "D6 7E D3");
        testStringIds(170, "80 56 80 FF 80 53");
    }

    @Test
    public void testTwoAndThreeByteStringIds()
    {
        testStringIds(65_449, "80 56 7F FE 80 53");
        testStringIds(65_450, "56 00 00 FF FF 00 53 00 00");
    }

    @Test
    public void testMostThreeByteStringIds()
    {
        // A payload with this many strings takes long to write, so this checks only what its size decides
        Assert.assertEquals(3, BaseStringIndex.getStringIdByteWidth(16_777_129));
        Assert.assertEquals(4, BaseStringIndex.getStringIdByteWidth(16_777_130));
        assertThreeByteStringId("56 00 00", 0);
        assertThreeByteStringId("FE FF FF", 16_777_128);
        assertThreeByteStringId("53 00 00", BaseStringIndex.getSpecialStringId("::"));
    }

    @Test
    public void testFourByteStringIds()
    {
        assumeHeapForFourByteStringIds();
        testStringIds(16_777_130, "00 00 00 00 00 FF FF A9 FF FF FF FD");
    }

    private void assertThreeByteStringId(String expected, int id)
    {
        byte[] bytes = BaseStringIndex.idToThreeBytes(id);
        Assert.assertEquals(expected, toHex(bytes));
        Assert.assertEquals(id, BaseStringIndex.threeBytesToId(bytes));
    }

    @Override
    protected int getExtensionVersion()
    {
        return 2;
    }

    @Override
    protected StringIndexerExtension getExtension()
    {
        return new StringIndexerV2();
    }
}
