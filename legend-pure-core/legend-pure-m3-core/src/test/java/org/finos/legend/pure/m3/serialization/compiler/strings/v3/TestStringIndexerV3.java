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
import org.eclipse.collections.impl.list.primitive.IntInterval;
import org.finos.legend.pure.m3.serialization.compiler.strings.AbstractTestStringIndexer;
import org.finos.legend.pure.m3.serialization.compiler.strings.StringIndexer;
import org.finos.legend.pure.m3.serialization.compiler.strings.StringIndexerExtension;
import org.finos.legend.pure.m4.serialization.Reader;
import org.finos.legend.pure.m4.serialization.Writer;
import org.finos.legend.pure.m4.serialization.binary.BinaryReaders;
import org.finos.legend.pure.m4.serialization.binary.BinaryWriters;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

public class TestStringIndexerV3 extends AbstractTestStringIndexer
{
    private static final String HEX_DIGITS = "0123456789ABCDEF";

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
        assertStringIds(168, 741, "11b99d733bdc11a8f0038df569cbfacf4ac912cc6f09b567133f5a2c5ba8e898", "D7 7E D4");
        assertStringIds(169, 749, "dba6cc407a42dc42990f403dca9b5184f3f5c9b504c2813e626e08f5a01002b5", "80 57 80 FF 80 54");
    }

    @Test
    public void testTwoAndThreeByteStringIds() throws NoSuchAlgorithmException
    {
        assertStringIds(65_448, 447_040, "0069d63112521ceb83b8bccddb1462381aa01d66cb2c4eceb254b605d9e0f5e4", "80 57 7F FE 80 54");
        assertStringIds(65_449, 447_050, "22247723c586b96fb53966f641484b94c3de9467d27bc46d6e5f8b7f39efe8a2", "57 00 00 FF FF 00 54 00 00");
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
        Assume.assumeTrue("Needs a heap of 3 GB", Runtime.getRuntime().maxMemory() >= 3L * 1024 * 1024 * 1024);
        assertStringIds(16_777_129, 156_660_200, "0a1953a943cec1ede06b5f13cc29989b939ebc3ea77014dea6cf9989383e59f6", "00 00 00 00 00 FF FF A8 FF FF FF FD");
    }

    /**
     * Check a payload whose table holds the decimal numerals from 0 up, and which then has the first and last of them and
     * a special string.
     */
    private void assertStringIds(int count, int expectedLength, String expectedSha256, String expectedIds) throws NoSuchAlgorithmException
    {
        StringIndexer indexer = StringIndexer.builder().withExtension(getExtension()).build();
        String last = Integer.toString(count - 1);

        ByteArrayOutputStream stream = new ByteArrayOutputStream(expectedLength);
        Writer writer = indexer.writeStringIndex(BinaryWriters.newBinaryWriter(stream), IntInterval.zeroTo(count - 1).asLazy().collect(Integer::toString));
        writer.writeString("0");
        writer.writeString(last);
        writer.writeString("::");
        byte[] bytes = stream.toByteArray();
        int idsLength = (expectedIds.length() + 1) / 3;
        Assert.assertEquals(expectedIds, toHex(Arrays.copyOfRange(bytes, bytes.length - idsLength, bytes.length)));
        Assert.assertEquals(expectedLength, bytes.length);
        Assert.assertEquals(expectedSha256, String.format("%064x", new BigInteger(1, MessageDigest.getInstance("SHA-256").digest(bytes))));

        Reader reader = indexer.readStringIndex(BinaryReaders.newBinaryReader(bytes));
        Assert.assertEquals("0", reader.readString());
        Assert.assertEquals(last, reader.readString());
        Assert.assertEquals("::", reader.readString());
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

    private static String toHex(byte[] bytes)
    {
        StringBuilder builder = new StringBuilder(bytes.length * 3);
        for (byte b : bytes)
        {
            if (builder.length() > 0)
            {
                builder.append(' ');
            }
            builder.append(HEX_DIGITS.charAt((b >>> 4) & 0xF)).append(HEX_DIGITS.charAt(b & 0xF));
        }
        return builder.toString();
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
