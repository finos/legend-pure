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

package org.finos.legend.pure.m3.serialization.compiler;

import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

public class TestCanonicalDeflater
{
    /**
     * Test vectors: name, SHA-256 of the input, and the output, in hex when it has at most 6 bytes and as its SHA-256
     * otherwise. The inputs are defined in {@link #vectorInputs()}.
     */
    private static final String[][] VECTORS = {
            {"empty", "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", "0300"},
            {"one-byte-00", "6e340b9cffb37a989ca544e6bb780a2c78901d3fb33738768511a30617afa01d", "630000"},
            {"one-byte-61", "ca978112ca1bbdcafac231b39a23dc4da786eff8147c4e72b9807785afee48bb", "4b0400"},
            {"one-byte-ff", "a8100ae6aa1940d0b663bb31cd466142ebbdbd5187131b92d93818987832eb89", "fb0f00"},
            {"abc-x10", "ebae678bcd141cc9b9d532b264f854096b645af41490c787218299e1bbc6510e", "4b4c4ac68300"},
            {"pangram-x2", "635241ac823ee4a81fbb410c92be616b0a89191083d8d7b5d232c823dc8df4f5", "c7982026e28934394d2f5831f59e601c65002394e7953d4a4783d941c9b48a1d"},
            {"a-x1000000", "cdc76e5c9914fb9281a1c7e284d73e67f1809a48a497200e046d39ccc7112cd0", "648ecd686bb5cc814c8f02f5f10bce205f7307b0491a7700610c303adad5b1ce"},
            {"bytes-0-255-x4", "785b0751fc2c53dc14a4ce3d800e69ef9ce1009eb327ccf458afe09c242c26c9", "02fa4c1018d01746438abee71aab3879b4a9bf5d7662b7115423f3ea1bfb9b3c"},
            {"lcg-100000", "1ef37abda5dc5ec15556f061d1a8fc9a547458583918dcca8d89c17b38f54fcd", "74dcb44593bad6fd392425728d603d13774cd25edb29ce6e1ae4cc4a94554b34"},
            {"lines-5000", "327c6f2071428ba1e777d790fc2246492101172b735e6f886b0258e8c2d7fa18", "68a30b96ebcab289ba11a0a171c1c2029417b7ea5a9a0b44c69383e5aec2890d"},
            {"lcg-32768-copy-1000", "5d579bc36184112cf0f4e4f423d4c8b793235fa8a26d55abb4be602178f3ebc4", "92dd36412e0992aa33ea897f4004e07e09d18e7180a2a62ccee280ba0cf90166"},
            {"lcg-32769-copy-1000", "c96d151822d3cac1a2e0b1db5f034a88e100d5b998961d87702a854749f48741", "15d49ccd3dbfbca23b0fd2b2b15be3833e270fe3506be8daee2a0e805d2ad352"},
            {"pairs-8192", "2b8bac8ddfa285d54974896f32ab0888489af08848483feff084df41ec4b92b8", "e547c8f39062eb6e50a1dde86387f582ce78cd57ba52762845a7e9981aad3375"},
    };

    private static final char[] HEX_DIGITS = "0123456789abcdef".toCharArray();

    @Test
    public void testVectors()
    {
        Map<String, byte[]> inputs = vectorInputs();
        Assert.assertEquals(VECTORS.length, inputs.size());
        for (String[] vector : VECTORS)
        {
            String name = vector[0];
            byte[] input = inputs.get(name);
            Assert.assertNotNull(name, input);
            Assert.assertEquals(name, vector[1], sha256(input));
            byte[] output = CanonicalDeflater.deflate(input);
            Assert.assertEquals(name, vector[2], (output.length <= 6) ? hex(output) : sha256(output));
            Assert.assertArrayEquals(name, input, inflate(output));
        }
    }

    @Test
    public void testEmpty()
    {
        // One final fixed block holding only the end-of-block code
        Assert.assertArrayEquals(new byte[]{0x03, 0x00}, CanonicalDeflater.deflate(new byte[0]));
        Assert.assertArrayEquals(new byte[]{0x03, 0x00}, CanonicalDeflater.deflate(new byte[]{1, 2, 3}, 2, 0));
    }

    @Test
    public void testOneByte()
    {
        for (int b = 0; b < 256; b++)
        {
            assertRoundTrip(new byte[]{(byte) b});
        }
    }

    @Test
    public void testShortInputs()
    {
        Random random = new Random(1);
        for (int length = 2; length < 300; length++)
        {
            byte[] data = new byte[length];
            for (int i = 0; i < length; i++)
            {
                data[i] = (byte) ('a' + random.nextInt(3));
            }
            assertRoundTrip(data);
        }
    }

    @Test
    public void testLongRunOfOneByte()
    {
        for (int length : new int[]{3, 4, 258, 259, 260, 261, 32768, 32769, 1_000_000})
        {
            byte[] data = new byte[length];
            Arrays.fill(data, (byte) 'a');
            byte[] encoded = assertRoundTrip(data);
            if (length >= 32768)
            {
                Assert.assertTrue(length + ": " + encoded.length, encoded.length < length / 100);
            }
        }
    }

    @Test
    public void testRandomData()
    {
        Random random = new Random(2);
        for (int length : new int[]{100, 65535, 65536, 200_000})
        {
            byte[] data = new byte[length];
            random.nextBytes(data);
            byte[] encoded = assertRoundTrip(data);
            // Incompressible input is stored: at most 5 bytes for each stored block, plus a byte for alignment
            int storedBlocks = (CanonicalDeflater.BLOCK_SYMBOLS + length - 1) / CanonicalDeflater.BLOCK_SYMBOLS + (length / 65535) + 1;
            Assert.assertTrue(length + ": " + encoded.length, encoded.length <= length + (6 * storedBlocks));
        }
    }

    @Test
    public void testLongerThanWindow()
    {
        // A 40,000-byte segment repeated: its copies are beyond the window, so they cannot be matched against the
        // previous copy, but matches within each copy still occur
        Random random = new Random(3);
        byte[] segment = text(random, 40_000);
        byte[] data = new byte[segment.length * 5];
        for (int i = 0; i < 5; i++)
        {
            System.arraycopy(segment, 0, data, i * segment.length, segment.length);
        }
        assertRoundTrip(data);

        // Random bytes, then a copy of the first 1,000 at exactly the window size, which matches, or one byte beyond
        // it, which cannot
        byte[] prefix = new byte[CanonicalDeflater.WINDOW_SIZE + 1];
        random.nextBytes(prefix);
        int[] sizes = new int[2];
        for (int i = 0; i < 2; i++)
        {
            int gap = CanonicalDeflater.WINDOW_SIZE + i;
            byte[] withCopy = Arrays.copyOf(prefix, gap + 1000);
            System.arraycopy(withCopy, 0, withCopy, gap, 1000);
            sizes[i] = assertRoundTrip(withCopy).length;
        }
        Assert.assertTrue(Arrays.toString(sizes), sizes[0] + 900 < sizes[1]);
    }

    @Test
    public void testLongerThanOneBlock()
    {
        assertRoundTrip(text(new Random(4), 500_000));

        // Exactly one block of literals, and one literal more, which needs a second block
        byte[] pairs = vectorInputs().get("pairs-8192");
        Assert.assertEquals(CanonicalDeflater.BLOCK_SYMBOLS, pairs.length);
        byte[] oneBlock = assertRoundTrip(pairs);
        byte[] twoBlocks = assertRoundTrip(Arrays.copyOf(pairs, pairs.length + 1));
        Assert.assertTrue(oneBlock.length < twoBlocks.length);
    }

    @Test
    public void testDeterministic()
    {
        Random random = new Random(5);
        for (int i = 0; i < 50; i++)
        {
            byte[] data = fuzzInput(random);
            Assert.assertArrayEquals(CanonicalDeflater.deflate(data), CanonicalDeflater.deflate(data.clone()));
        }
    }

    @Test
    public void testOffset()
    {
        Random random = new Random(6);
        byte[] data = text(random, 10_000);
        byte[] padded = new byte[data.length + 20];
        random.nextBytes(padded);
        System.arraycopy(data, 0, padded, 7, data.length);
        Assert.assertArrayEquals(CanonicalDeflater.deflate(data), CanonicalDeflater.deflate(padded, 7, data.length));
    }

    @Test
    public void testOutOfBounds()
    {
        byte[] data = new byte[10];
        Assert.assertThrows(IndexOutOfBoundsException.class, () -> CanonicalDeflater.deflate(data, -1, 5));
        Assert.assertThrows(IndexOutOfBoundsException.class, () -> CanonicalDeflater.deflate(data, 0, -1));
        Assert.assertThrows(IndexOutOfBoundsException.class, () -> CanonicalDeflater.deflate(data, 6, 5));
        Assert.assertThrows(IndexOutOfBoundsException.class, () -> CanonicalDeflater.deflate(data, 11, 0));
    }

    @Test
    public void testFuzz()
    {
        Random random = new Random(7);
        for (int iteration = 0; iteration < 1000; iteration++)
        {
            byte[] data = fuzzInput(random);
            Assert.assertArrayEquals("iteration " + iteration, data, inflate(CanonicalDeflater.deflate(data)));
        }
    }

    @Test
    public void testCodeLengthsAreOptimalAndComplete()
    {
        Random random = new Random(8);
        for (int iteration = 0; iteration < 5000; iteration++)
        {
            int size = 2 + random.nextInt(300);
            int[] freq = new int[size];
            int mode = random.nextInt(4);
            for (int i = 0; i < size; i++)
            {
                switch (mode)
                {
                    case 0:
                    {
                        freq[i] = (random.nextInt(3) == 0) ? 0 : (1 + random.nextInt(1000));
                        break;
                    }
                    case 1:
                    {
                        // Fibonacci-like weights force long codes, so the limit binds
                        freq[i] = (random.nextInt(2) == 0) ? 0 : (int) Math.min(Integer.MAX_VALUE >> 16, Math.round(Math.pow(1.6, random.nextInt(40))));
                        break;
                    }
                    case 2:
                    {
                        freq[i] = (random.nextInt(10) == 0) ? (1 + random.nextInt(5)) : 0;
                        break;
                    }
                    default:
                    {
                        freq[i] = 1 + random.nextInt(2);
                    }
                }
            }
            int used = 0;
            for (int f : freq)
            {
                used += (f > 0) ? 1 : 0;
            }
            for (int maxBits : new int[]{7, 15})
            {
                if (used > (1 << maxBits))
                {
                    continue;
                }
                int[] lengths = CanonicalDeflater.codeLengths(freq, maxBits);
                double kraft = 0;
                int coded = 0;
                long cost = 0;
                for (int i = 0; i < size; i++)
                {
                    Assert.assertTrue(lengths[i] <= maxBits);
                    if (freq[i] > 0)
                    {
                        Assert.assertTrue(lengths[i] > 0);
                    }
                    if (lengths[i] > 0)
                    {
                        kraft += Math.pow(2, -lengths[i]);
                        coded++;
                    }
                    cost += (long) freq[i] * lengths[i];
                }
                Assert.assertEquals("complete code", 1.0, kraft, 0.0);
                Assert.assertTrue(coded >= 2);
                if (used >= 2)
                {
                    long[] huffman = huffman(freq);
                    if (huffman[1] <= maxBits)
                    {
                        Assert.assertEquals("optimal when the limit does not bind", huffman[0], cost);
                    }
                    else
                    {
                        Assert.assertTrue(cost >= huffman[0]);
                    }
                }
            }
        }
    }

    @Test
    public void testCodeLengthsForFewSymbols()
    {
        Assert.assertArrayEquals(new int[]{1, 1, 0, 0}, CanonicalDeflater.codeLengths(new int[]{0, 0, 0, 0}, 15));
        Assert.assertArrayEquals(new int[]{1, 0, 1, 0}, CanonicalDeflater.codeLengths(new int[]{0, 0, 5, 0}, 15));
        Assert.assertArrayEquals(new int[]{1, 1, 0, 0}, CanonicalDeflater.codeLengths(new int[]{0, 3, 0, 0}, 15));
        Assert.assertArrayEquals(new int[]{0, 1, 0, 1}, CanonicalDeflater.codeLengths(new int[]{0, 3, 0, 9}, 15));
        // Symbols sort by frequency, then symbol, and earlier symbols get the longer codes, so among equal frequencies
        // the highest-numbered symbols get the shortest codes
        Assert.assertArrayEquals(new int[]{1, 2, 2}, CanonicalDeflater.codeLengths(new int[]{2, 1, 1}, 15));
        Assert.assertArrayEquals(new int[]{2, 2, 1}, CanonicalDeflater.codeLengths(new int[]{1, 1, 1}, 15));
    }

    @Test
    public void testRunLengthEncodingDecodes()
    {
        Random random = new Random(9);
        int[] entries = new int[400];
        for (int iteration = 0; iteration < 5000; iteration++)
        {
            int count = 1 + random.nextInt(316);
            int[] lengths = new int[count];
            int i = 0;
            while (i < count)
            {
                int value = (random.nextInt(3) == 0) ? 0 : random.nextInt(16);
                int run = 1 + random.nextInt(random.nextBoolean() ? 3 : 160);
                for (int j = 0; (j < run) && (i < count); j++)
                {
                    lengths[i++] = value;
                }
            }
            int entryCount = CanonicalDeflater.runLengthEncode(lengths, count, entries);
            int[] decoded = new int[count];
            int d = 0;
            int previous = -1;
            for (int e = 0; e < entryCount; e++)
            {
                int symbol = entries[e] & 0xFF;
                int extra = entries[e] >>> 8;
                switch (symbol)
                {
                    case 16:
                    {
                        Assert.assertTrue((previous > 0) && (extra <= 3));
                        for (int r = 0; r < 3 + extra; r++)
                        {
                            decoded[d++] = previous;
                        }
                        break;
                    }
                    case 17:
                    {
                        Assert.assertTrue(extra <= 7);
                        for (int r = 0; r < 3 + extra; r++)
                        {
                            decoded[d++] = 0;
                        }
                        previous = 0;
                        break;
                    }
                    case 18:
                    {
                        Assert.assertTrue(extra <= 127);
                        for (int r = 0; r < 11 + extra; r++)
                        {
                            decoded[d++] = 0;
                        }
                        previous = 0;
                        break;
                    }
                    default:
                    {
                        Assert.assertTrue(symbol < 16);
                        decoded[d++] = symbol;
                        previous = symbol;
                    }
                }
            }
            Assert.assertArrayEquals(lengths, decoded);
        }
    }

    @Test
    public void testStoredBits()
    {
        Assert.assertEquals(40, CanonicalDeflater.storedBits(0, 0));
        Assert.assertEquals(3 + 0 + 32 + 8, CanonicalDeflater.storedBits(5, 1));
        Assert.assertEquals(3 + 7 + 32 + 8, CanonicalDeflater.storedBits(6, 1));
        Assert.assertEquals(40 + (8L * 65535) + 40 + 8, CanonicalDeflater.storedBits(0, 65536));
    }

    // Inputs

    /**
     * The inputs of the test vectors, by name. Each is defined so that any language can make it: {@code lcg-*} from a
     * linear congruential generator, {@code lines-5000} from numbered lines of text.
     */
    private static Map<String, byte[]> vectorInputs()
    {
        Map<String, byte[]> inputs = new LinkedHashMap<>();
        inputs.put("empty", new byte[0]);
        inputs.put("one-byte-00", new byte[]{0});
        inputs.put("one-byte-61", new byte[]{'a'});
        inputs.put("one-byte-ff", new byte[]{(byte) 0xFF});
        inputs.put("abc-x10", repeat("abc".getBytes(StandardCharsets.US_ASCII), 10));
        inputs.put("pangram-x2", "The quick brown fox jumps over the lazy dog. The quick brown fox jumps over the lazy dog.".getBytes(StandardCharsets.US_ASCII));
        inputs.put("a-x1000000", repeat(new byte[]{'a'}, 1_000_000));
        byte[] bytes = new byte[256];
        for (int i = 0; i < bytes.length; i++)
        {
            bytes[i] = (byte) i;
        }
        inputs.put("bytes-0-255-x4", repeat(bytes, 4));
        inputs.put("lcg-100000", lcg(100_000));
        StringBuilder lines = new StringBuilder();
        for (int n = 0; n < 5000; n++)
        {
            lines.append("line ").append(n).append(": the quick brown fox jumps over the lazy dog\n");
        }
        inputs.put("lines-5000", lines.toString().getBytes(StandardCharsets.US_ASCII));
        for (int gap : new int[]{32768, 32769})
        {
            byte[] withCopy = Arrays.copyOf(lcg(gap), gap + 1000);
            System.arraycopy(withCopy, 0, withCopy, gap, 1000);
            inputs.put("lcg-" + gap + "-copy-1000", withCopy);
        }
        byte[] pairs = new byte[2 * 8192];
        for (int i = 0; i < 8192; i++)
        {
            pairs[2 * i] = (byte) (i >>> 8);
            pairs[(2 * i) + 1] = (byte) i;
        }
        inputs.put("pairs-8192", pairs);
        return inputs;
    }

    /**
     * {@code count} bytes: x(0) = 1, x(i + 1) = (1103515245 * x(i) + 12345) mod 2^31, and byte i is bits 16 to 23 of
     * x(i + 1).
     */
    private static byte[] lcg(int count)
    {
        byte[] bytes = new byte[count];
        long x = 1;
        for (int i = 0; i < count; i++)
        {
            x = ((1103515245L * x) + 12345L) & 0x7FFFFFFFL;
            bytes[i] = (byte) (x >>> 16);
        }
        return bytes;
    }

    private static byte[] repeat(byte[] unit, int times)
    {
        byte[] bytes = new byte[unit.length * times];
        for (int i = 0; i < times; i++)
        {
            System.arraycopy(unit, 0, bytes, i * unit.length, unit.length);
        }
        return bytes;
    }

    /**
     * Text-like bytes: words from a small vocabulary, so that matches of every length occur.
     */
    private static byte[] text(Random random, int length)
    {
        String[] words = new String[200];
        for (int i = 0; i < words.length; i++)
        {
            StringBuilder word = new StringBuilder();
            int n = 1 + random.nextInt(12);
            for (int j = 0; j < n; j++)
            {
                word.append((char) ('a' + random.nextInt(26)));
            }
            words[i] = word.toString();
        }
        ByteArrayOutputStream stream = new ByteArrayOutputStream(length + 20);
        while (stream.size() < length)
        {
            byte[] word = words[(int) Math.min(words.length - 1, Math.abs(random.nextGaussian()) * 40)].getBytes(StandardCharsets.US_ASCII);
            stream.write(word, 0, word.length);
            stream.write((random.nextInt(8) == 0) ? '\n' : ' ');
        }
        return Arrays.copyOf(stream.toByteArray(), length);
    }

    /**
     * Inputs that mix random bytes, runs, small alphabets, and copies from earlier at any distance.
     */
    private static byte[] fuzzInput(Random random)
    {
        int length;
        switch (random.nextInt(4))
        {
            case 0:
            {
                length = random.nextInt(64);
                break;
            }
            case 1:
            {
                length = random.nextInt(4096);
                break;
            }
            case 2:
            {
                length = random.nextInt(70_000);
                break;
            }
            default:
            {
                length = random.nextInt(300_000);
            }
        }
        byte[] data = new byte[length];
        int i = 0;
        while (i < length)
        {
            int piece = Math.min(length - i, 1 + random.nextInt(random.nextBoolean() ? 16 : 2000));
            switch (random.nextInt(5))
            {
                case 0:
                {
                    for (int j = 0; j < piece; j++)
                    {
                        data[i + j] = (byte) random.nextInt(256);
                    }
                    break;
                }
                case 1:
                {
                    Arrays.fill(data, i, i + piece, (byte) random.nextInt(256));
                    break;
                }
                case 2:
                {
                    int alphabet = 1 + random.nextInt(4);
                    for (int j = 0; j < piece; j++)
                    {
                        data[i + j] = (byte) random.nextInt(alphabet);
                    }
                    break;
                }
                default:
                {
                    if (i == 0)
                    {
                        data[i] = (byte) random.nextInt(256);
                        piece = 1;
                    }
                    else
                    {
                        int distance = 1 + random.nextInt(Math.min(i, random.nextBoolean() ? 300 : 40_000));
                        for (int j = 0; j < piece; j++)
                        {
                            data[i + j] = data[i + j - distance];
                        }
                    }
                }
            }
            i += piece;
        }
        return data;
    }

    // Helpers

    private static byte[] assertRoundTrip(byte[] data)
    {
        byte[] encoded = CanonicalDeflater.deflate(data);
        Assert.assertArrayEquals(data, inflate(encoded));
        return encoded;
    }

    /**
     * Inflate one raw deflate stream, which must end exactly at the end of {@code encoded}.
     */
    private static byte[] inflate(byte[] encoded)
    {
        Inflater inflater = new Inflater(true);
        try
        {
            inflater.setInput(encoded);
            ByteArrayOutputStream stream = new ByteArrayOutputStream();
            byte[] buffer = new byte[1 << 16];
            while (!inflater.finished())
            {
                int n = inflater.inflate(buffer);
                if ((n == 0) && !inflater.finished() && (inflater.needsInput() || inflater.needsDictionary()))
                {
                    throw new AssertionError("truncated deflate stream");
                }
                stream.write(buffer, 0, n);
            }
            Assert.assertEquals("bytes after the deflate stream", 0, inflater.getRemaining());
            return stream.toByteArray();
        }
        catch (DataFormatException e)
        {
            throw new AssertionError(e);
        }
        finally
        {
            inflater.end();
        }
    }

    /**
     * Unrestricted Huffman coding: the total cost and the length of the longest code.
     */
    private static long[] huffman(int[] freq)
    {
        // Each node: its weight, and the depth of the deepest leaf below it
        PriorityQueue<long[]> queue = new PriorityQueue<>((a, b) -> (a[0] != b[0]) ? Long.compare(a[0], b[0]) : Long.compare(a[1], b[1]));
        for (int f : freq)
        {
            if (f > 0)
            {
                queue.add(new long[]{f, 0});
            }
        }
        long cost = 0;
        while (queue.size() > 1)
        {
            long[] a = queue.poll();
            long[] b = queue.poll();
            cost += a[0] + b[0];
            queue.add(new long[]{a[0] + b[0], Math.max(a[1], b[1]) + 1});
        }
        return new long[]{cost, queue.peek()[1]};
    }

    private static String sha256(byte[] bytes)
    {
        try
        {
            return hex(MessageDigest.getInstance("SHA-256").digest(bytes));
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new AssertionError(e);
        }
    }

    private static String hex(byte[] bytes)
    {
        char[] chars = new char[2 * bytes.length];
        for (int i = 0; i < bytes.length; i++)
        {
            chars[2 * i] = HEX_DIGITS[(bytes[i] >>> 4) & 0xF];
            chars[(2 * i) + 1] = HEX_DIGITS[bytes[i] & 0xF];
        }
        return new String(chars);
    }
}
