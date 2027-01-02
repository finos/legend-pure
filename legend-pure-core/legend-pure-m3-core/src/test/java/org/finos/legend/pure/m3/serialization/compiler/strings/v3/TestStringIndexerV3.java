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

package org.finos.legend.pure.m3.serialization.compiler.strings.v3;

import org.eclipse.collections.api.factory.Lists;
import org.finos.legend.pure.m3.serialization.compiler.strings.AbstractTestStringIndexer;
import org.finos.legend.pure.m3.serialization.compiler.strings.StringIndexerExtension;
import org.junit.Assert;
import org.junit.Test;

import java.math.BigInteger;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public class TestStringIndexerV3 extends AbstractTestStringIndexer
{
    @Test
    public void testOneQuoteInBracketsBytes()
    {
        // simple bracketed: the quote after '[' or '=' is also the quote before ']'
        assertBytes("00 00 00 03 00 00 00 03 02 01 27 02 01 78 C0 D8 D7 D9", "x[']");
        assertBytes("00 00 00 03 00 00 00 02 02 01 27 C0 D5 D7 D8", "[']");
        assertBytes("00 00 00 03 00 00 00 03 02 01 61 02 03 6B 3D 27 C0 D7 D8 D9", "a[k=']");

        // quoted and keyed: the quotes are different characters
        assertBytes("00 00 00 03 00 00 00 02 02 01 61 C8 D7 D5 D8", "a['']");
        assertBytes("00 00 00 03 00 00 00 03 02 01 61 02 01 6B C4 D7 D8 D5 D9", "a[k='']");
    }

    // The tests of string id widths have the test vectors in section 13 of docs/reference/pelt-format.md

    @Test
    public void testOneAndTwoByteStringIds() throws NoSuchAlgorithmException
    {
        testStringIds(168, 741, "11b99d733bdc11a8f0038df569cbfacf4ac912cc6f09b567133f5a2c5ba8e898", "D7 7E D4");
        testStringIds(169, 749, "dba6cc407a42dc42990f403dca9b5184f3f5c9b504c2813e626e08f5a01002b5", "80 57 80 FF 80 54");
    }

    @Test
    public void testTwoAndThreeByteStringIds() throws NoSuchAlgorithmException
    {
        testStringIds(65_448, 447_040, "0069d63112521ceb83b8bccddb1462381aa01d66cb2c4eceb254b605d9e0f5e4", "80 57 7F FE 80 54");
        testStringIds(65_449, 447_050, "22247723c586b96fb53966f641484b94c3de9467d27bc46d6e5f8b7f39efe8a2", "57 00 00 FF FF 00 54 00 00");
    }

    @Test
    public void testMostThreeByteStringIds()
    {
        // A payload with this many strings takes long to write, so this checks only what its size decides
        Assert.assertEquals(3, BaseStringIndex.getStringIdByteWidth(16_777_128));
        Assert.assertEquals(4, BaseStringIndex.getStringIdByteWidth(16_777_129));
        assertThreeByteStringId("57 00 00", 0);
        assertThreeByteStringId("FE FF FF", 16_777_127);
        assertThreeByteStringId("54 00 00", BaseStringIndex.getSpecialStringId("::"));
    }

    @Test
    public void testFourByteStringIds() throws NoSuchAlgorithmException
    {
        assumeHeapForFourByteStringIds();
        testStringIds(16_777_129, 156_660_200, "0a1953a943cec1ede06b5f13cc29989b939ebc3ea77014dea6cf9989383e59f6", "00 00 00 00 00 FF FF A8 FF FF FF FD");
    }

    private void testStringIds(int count, int expectedLength, String expectedSha256, String expectedIds) throws NoSuchAlgorithmException
    {
        byte[] bytes = testStringIds(count, expectedIds);
        Assert.assertEquals(expectedLength, bytes.length);
        Assert.assertEquals(expectedSha256, String.format("%064x", new BigInteger(1, MessageDigest.getInstance("SHA-256").digest(bytes))));
    }

    private void assertThreeByteStringId(String expected, int id)
    {
        byte[] bytes = BaseStringIndex.idToThreeBytes(id);
        Assert.assertEquals(expected, toHex(bytes));
        Assert.assertEquals(id, BaseStringIndex.threeBytesToId(bytes));
    }

    private void assertBytes(String expected, String... strings)
    {
        Assert.assertEquals(String.join(", ", strings), expected, toHex(toBytes(Lists.immutable.with(strings))));
    }

    @Override
    protected int getExtensionVersion()
    {
        return 3;
    }

    @Override
    protected StringIndexerExtension getExtension()
    {
        return new StringIndexerV3();
    }
}
