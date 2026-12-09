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

import java.util.Arrays;

/**
 * The canonical raw deflate encoder of PELT serialization, with which element V2 and module metadata V3 compress their
 * payloads. For each input it writes exactly one deflate stream (RFC 1951), so its output is a function of its input
 * alone, whatever the JDK, zlib build, or platform. Every choice that RFC 1951 leaves to an encoder is fixed: matches,
 * block boundaries, block types, Huffman code lengths, and the encoding of code lengths. The output has no zlib or gzip
 * wrapper, and any inflater decodes it.
 * <p>
 * The rules, in brief:
 * <ul>
 *   <li><b>Matching.</b> The whole input is matched in one pass. A multiplicative hash of the next three bytes
 *       (the bytes as a little-endian 24-bit integer, times 0x9E3779B1, top 15 bits) indexes chains of earlier
 *       positions, which a search visits from the most recent, at most 256 of them (64 when the pending match is at
 *       least 8 long), within a window of 32,768 bytes. A candidate replaces the best match only if it is strictly
 *       longer, and a search stops at a match of 128. A match of 3 bytes more than 4,096 bytes back counts as
 *       none.</li>
 *   <li><b>Lazy matching.</b> A match is held for one position, and emitted unless the next position has a longer
 *       one. A held match of at least 32 is emitted without a search at the next position.</li>
 *   <li><b>Blocks.</b> A block for every 16,384 symbols, and the last for the rest. Each is stored, fixed, or
 *       dynamic, whichever takes the fewest bits, with ties going to stored, then fixed.</li>
 *   <li><b>Huffman codes.</b> Code lengths come from package-merge, limited to 15 bits (7 for the code length
 *       code), with symbols sorted by frequency and then by symbol number. Every code is complete: an alphabet in
 *       which fewer than two symbols occur gets codes of one bit for its lowest-numbered symbols until two have
 *       them.</li>
 *   <li><b>Dynamic block headers.</b> The literal/length and distance code lengths are run-length encoded as one
 *       sequence, each maximal run on its own, greedily; HLIT, HDIST, and HCLEN are as small as they can be.</li>
 * </ul>
 * <p>
 * The output is frozen, since it is part of the PELT format: changing any rule or value here changes the bytes of PELT
 * files, and writers in other languages implement the same rules to write the same bytes. A different encoder needs a
 * new serializer extension version. This is not a general-purpose compressor, and it is not to be changed for other
 * purposes: other code that needs compression should use another encoder.
 * <p>
 * The matching values are zlib's for level 7, but the encoder is not zlib's and does not reproduce its output.
 */
public final class CanonicalDeflater
{
    // Format constants (RFC 1951)
    static final int WINDOW_SIZE = 32768;
    private static final int WINDOW_MASK = WINDOW_SIZE - 1;
    private static final int MIN_MATCH = 3;
    private static final int MAX_MATCH = 258;
    private static final int MAX_STORED = 65535;
    private static final int END_OF_BLOCK = 256;
    private static final int LIT_LEN_SYMBOLS = 286;
    private static final int DIST_SYMBOLS = 30;
    private static final int CODE_LENGTH_SYMBOLS = 19;
    private static final int MAX_BITS = 15;
    private static final int MAX_CODE_LENGTH_BITS = 7;
    private static final int[] CODE_LENGTH_ORDER = {16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15};
    private static final int[] LENGTH_BASE = {3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258};
    private static final int[] LENGTH_EXTRA = {0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0};
    private static final int[] DIST_BASE = {1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577};
    private static final int[] DIST_EXTRA = {0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13};

    // The encoder's frozen values
    static final int BLOCK_SYMBOLS = 16384;
    private static final int GOOD_LENGTH = 8;
    private static final int MAX_LAZY = 32;
    private static final int NICE_LENGTH = 128;
    private static final int MAX_CHAIN = 256;
    private static final int TOO_FAR = 4096;
    private static final int HASH_BITS = 15;
    private static final int HASH_SIZE = 1 << HASH_BITS;
    private static final int HASH_MULTIPLIER = 0x9E3779B1;

    private static final byte[] LENGTH_CODE = new byte[MAX_MATCH + 1];
    private static final byte[] DIST_CODE = new byte[WINDOW_SIZE + 1];
    private static final int[] FIXED_LIT_LEN_LENGTHS = new int[LIT_LEN_SYMBOLS];
    private static final int[] FIXED_LIT_LEN_CODES;
    private static final int[] FIXED_DIST_LENGTHS = new int[DIST_SYMBOLS];
    private static final int[] FIXED_DIST_CODES;

    static
    {
        for (int code = 0; code < LENGTH_BASE.length; code++)
        {
            int end = (code + 1 < LENGTH_BASE.length) ? LENGTH_BASE[code + 1] : (MAX_MATCH + 1);
            for (int length = LENGTH_BASE[code]; length < end; length++)
            {
                LENGTH_CODE[length] = (byte) code;
            }
        }
        for (int code = 0; code < DIST_BASE.length; code++)
        {
            int end = (code + 1 < DIST_BASE.length) ? DIST_BASE[code + 1] : (WINDOW_SIZE + 1);
            for (int distance = DIST_BASE[code]; distance < end; distance++)
            {
                DIST_CODE[distance] = (byte) code;
            }
        }
        // The fixed code covers 288 literal/length symbols, of which 286 and 287 never occur
        int[] fixedLengths = new int[288];
        for (int symbol = 0; symbol < fixedLengths.length; symbol++)
        {
            fixedLengths[symbol] = (symbol < 144) ? 8 : ((symbol < 256) ? 9 : ((symbol < 280) ? 7 : 8));
        }
        System.arraycopy(fixedLengths, 0, FIXED_LIT_LEN_LENGTHS, 0, LIT_LEN_SYMBOLS);
        FIXED_LIT_LEN_CODES = Arrays.copyOf(canonicalCodes(fixedLengths), LIT_LEN_SYMBOLS);
        Arrays.fill(FIXED_DIST_LENGTHS, 5);
        FIXED_DIST_CODES = canonicalCodes(FIXED_DIST_LENGTHS);
    }

    private final byte[] data;
    private final int start;
    private final int length;

    // Hash chains: head holds the most recent position for each hash, or -1, and prev links each position to the
    // previous one with the same hash. A search never follows a link from a position more than a window back, so prev
    // holds one window of positions, by position modulo the window size.
    private final int[] head = new int[HASH_SIZE];
    private final int[] prev;

    // The current block: its symbols, and the input bytes they cover, from blockStart to blockEnd. A literal is its
    // byte (0 to 255), and a match is (length << 16) | distance.
    private final int[] symbols;
    private int symbolCount = 0;
    private int blockStart;
    private int blockEnd;

    private final BitWriter out;

    // Working arrays for each block
    private final int[] litFreq = new int[LIT_LEN_SYMBOLS];
    private final int[] distFreq = new int[DIST_SYMBOLS];
    private final int[] codeLengthFreq = new int[CODE_LENGTH_SYMBOLS];
    private final int[] concatenatedLengths = new int[LIT_LEN_SYMBOLS + DIST_SYMBOLS];
    private final int[] runLengthSymbols = new int[LIT_LEN_SYMBOLS + DIST_SYMBOLS];

    private CanonicalDeflater(byte[] data, int start, int length)
    {
        this.data = data;
        this.start = start;
        this.length = length;
        Arrays.fill(this.head, -1);
        this.prev = new int[Math.min(length, WINDOW_SIZE)];
        this.symbols = new int[Math.min(length, BLOCK_SYMBOLS)];
        this.blockStart = start;
        this.blockEnd = start;
        this.out = new BitWriter((length / 4) + 64);
    }

    /**
     * Compress all of {@code data} as one complete raw deflate stream.
     *
     * @param data bytes to compress
     * @return the deflate stream
     */
    public static byte[] deflate(byte[] data)
    {
        return deflate(data, 0, data.length);
    }

    /**
     * Compress {@code length} bytes of {@code data}, starting at {@code offset}, as one complete raw deflate stream.
     * The output depends only on those bytes.
     *
     * @param data   array holding the bytes to compress
     * @param offset index of the first byte to compress
     * @param length number of bytes to compress
     * @return the deflate stream
     */
    public static byte[] deflate(byte[] data, int offset, int length)
    {
        if ((offset < 0) || (length < 0) || (offset > data.length - length))
        {
            throw new IndexOutOfBoundsException("offset: " + offset + ", length: " + length + ", array length: " + data.length);
        }
        CanonicalDeflater deflater = new CanonicalDeflater(data, offset, length);
        deflater.parse();
        deflater.writeBlock(true);
        deflater.out.alignToByte();
        return deflater.out.toByteArray();
    }

    // Matching

    private static int hash(byte[] data, int i)
    {
        int threeBytes = (data[i] & 0xFF) | ((data[i + 1] & 0xFF) << 8) | ((data[i + 2] & 0xFF) << 16);
        return (threeBytes * HASH_MULTIPLIER) >>> (32 - HASH_BITS);
    }

    /**
     * Parse the input into symbols, with one-step lazy matching, writing each block as it fills, except the last.
     */
    private void parse()
    {
        byte[] data = this.data;
        int start = this.start;
        int n = this.length;
        int[] head = this.head;
        int[] prev = this.prev;

        // Whether the byte before p is held back, and the match found there (of length 0 if none)
        boolean held = false;
        int heldLength = 0;
        int heldDistance = 0;
        int p = 0;
        while (p < n)
        {
            int length = 0;
            int distance = 0;
            if (p + MIN_MATCH <= n)
            {
                int h = hash(data, start + p);
                int candidate = head[h];
                if ((candidate >= 0) && !(held && (heldLength >= MAX_LAZY)))
                {
                    int match = longestMatch(p, candidate, held ? heldLength : 0);
                    length = match >>> 16;
                    distance = match & 0xFFFF;
                    if ((length == MIN_MATCH) && (distance > TOO_FAR))
                    {
                        length = 0;
                        distance = 0;
                    }
                }
                prev[p & WINDOW_MASK] = candidate;
                head[h] = p;
            }
            if (held)
            {
                if ((heldLength >= MIN_MATCH) && (length <= heldLength))
                {
                    // Emit the held match, and insert the positions it covers that have not been inserted
                    addSymbol((heldLength << 16) | heldDistance, heldLength);
                    int end = p - 1 + heldLength;
                    int lastInsert = Math.min(end, n - MIN_MATCH + 1);
                    for (int q = p + 1; q < lastInsert; q++)
                    {
                        int qh = hash(data, start + q);
                        prev[q & WINDOW_MASK] = head[qh];
                        head[qh] = q;
                    }
                    p = end;
                    held = false;
                    continue;
                }
                addSymbol(data[start + p - 1] & 0xFF, 1);
            }
            held = true;
            heldLength = length;
            heldDistance = distance;
            p++;
        }
        if (held)
        {
            addSymbol(data[start + n - 1] & 0xFF, 1);
        }
    }

    /**
     * The longest match at {@code p} among at most the chain limit's candidates, from the most recent; among equally
     * long matches, the nearest. Returns (length << 16) | distance, or 0 if there is no match of at least 3 bytes.
     */
    private int longestMatch(int p, int candidate, int heldLength)
    {
        byte[] data = this.data;
        int[] prev = this.prev;
        int chain = (heldLength >= GOOD_LENGTH) ? (MAX_CHAIN >> 2) : MAX_CHAIN;
        int limit = Math.min(MAX_MATCH, this.length - p);
        int nice = Math.min(NICE_LENGTH, limit);
        int scan = this.start + p;
        int best = 0;
        int bestDistance = 0;
        int c = candidate;
        while ((c >= 0) && (p - c <= WINDOW_SIZE) && (chain-- > 0))
        {
            int match = this.start + c;
            // A candidate longer than the best match agrees with p at the best match's length; best < limit here
            if (data[match + best] == data[scan + best])
            {
                int length = 0;
                while ((length < limit) && (data[match + length] == data[scan + length]))
                {
                    length++;
                }
                if (length > best)
                {
                    best = length;
                    bestDistance = p - c;
                    if (best >= nice)
                    {
                        break;
                    }
                }
            }
            // c is within a window of p, so no later position has replaced its link yet
            c = prev[c & WINDOW_MASK];
        }
        return (best >= MIN_MATCH) ? ((best << 16) | bestDistance) : 0;
    }

    private void addSymbol(int symbol, int byteCount)
    {
        if (this.symbolCount == BLOCK_SYMBOLS)
        {
            // A full block is the last only if no symbol follows it
            writeBlock(false);
            this.symbolCount = 0;
            this.blockStart = this.blockEnd;
        }
        this.symbols[this.symbolCount++] = symbol;
        this.blockEnd += byteCount;
    }

    // Blocks

    private void writeBlock(boolean last)
    {
        int[] symbols = this.symbols;
        int count = this.symbolCount;
        int[] litFreq = this.litFreq;
        int[] distFreq = this.distFreq;
        Arrays.fill(litFreq, 0);
        Arrays.fill(distFreq, 0);
        long extraBits = 0;
        for (int i = 0; i < count; i++)
        {
            int symbol = symbols[i];
            if (symbol < 256)
            {
                litFreq[symbol]++;
            }
            else
            {
                int lengthCode = LENGTH_CODE[symbol >>> 16];
                int distCode = DIST_CODE[symbol & 0xFFFF];
                litFreq[257 + lengthCode]++;
                distFreq[distCode]++;
                extraBits += LENGTH_EXTRA[lengthCode] + DIST_EXTRA[distCode];
            }
        }
        litFreq[END_OF_BLOCK] = 1;

        // Dynamic: code lengths, the run-length encoded code length sequence, and the code length code
        int[] litLengths = codeLengths(litFreq, MAX_BITS);
        int[] distLengths = codeLengths(distFreq, MAX_BITS);
        int hlit = Math.max(257, lastNonZero(litLengths) + 1);
        int hdist = Math.max(1, lastNonZero(distLengths) + 1);
        System.arraycopy(litLengths, 0, this.concatenatedLengths, 0, hlit);
        System.arraycopy(distLengths, 0, this.concatenatedLengths, hlit, hdist);
        int runLengthCount = runLengthEncode(this.concatenatedLengths, hlit + hdist, this.runLengthSymbols);
        Arrays.fill(this.codeLengthFreq, 0);
        for (int i = 0; i < runLengthCount; i++)
        {
            this.codeLengthFreq[this.runLengthSymbols[i] & 0xFF]++;
        }
        int[] codeLengthLengths = codeLengths(this.codeLengthFreq, MAX_CODE_LENGTH_BITS);
        int hclen = CODE_LENGTH_SYMBOLS;
        while ((hclen > 4) && (codeLengthLengths[CODE_LENGTH_ORDER[hclen - 1]] == 0))
        {
            hclen--;
        }

        // The exact cost of each block type, from its header bits through its end-of-block code
        long dynamicBits = 3 + 5 + 5 + 4 + (3L * hclen) + extraBits;
        for (int i = 0; i < runLengthCount; i++)
        {
            int symbol = this.runLengthSymbols[i] & 0xFF;
            dynamicBits += codeLengthLengths[symbol] + runLengthExtraBits(symbol);
        }
        long fixedBits = 3 + extraBits;
        for (int symbol = 0; symbol < LIT_LEN_SYMBOLS; symbol++)
        {
            dynamicBits += (long) litFreq[symbol] * litLengths[symbol];
            fixedBits += (long) litFreq[symbol] * FIXED_LIT_LEN_LENGTHS[symbol];
        }
        for (int symbol = 0; symbol < DIST_SYMBOLS; symbol++)
        {
            dynamicBits += (long) distFreq[symbol] * distLengths[symbol];
            fixedBits += (long) distFreq[symbol] * FIXED_DIST_LENGTHS[symbol];
        }
        long storedBits = storedBits(this.out.bitPosition(), this.blockEnd - this.blockStart);

        // The smallest; ties go to stored, then fixed, then dynamic
        BitWriter out = this.out;
        if ((storedBits <= fixedBits) && (storedBits <= dynamicBits))
        {
            writeStored(last);
        }
        else if (fixedBits <= dynamicBits)
        {
            out.writeBits(last ? 1 : 0, 1);
            out.writeBits(1, 2);
            writeSymbols(FIXED_LIT_LEN_CODES, FIXED_LIT_LEN_LENGTHS, FIXED_DIST_CODES, FIXED_DIST_LENGTHS);
        }
        else
        {
            out.writeBits(last ? 1 : 0, 1);
            out.writeBits(2, 2);
            out.writeBits(hlit - 257, 5);
            out.writeBits(hdist - 1, 5);
            out.writeBits(hclen - 4, 4);
            for (int i = 0; i < hclen; i++)
            {
                out.writeBits(codeLengthLengths[CODE_LENGTH_ORDER[i]], 3);
            }
            int[] codeLengthCodes = canonicalCodes(codeLengthLengths);
            for (int i = 0; i < runLengthCount; i++)
            {
                int entry = this.runLengthSymbols[i];
                int symbol = entry & 0xFF;
                out.writeBits(codeLengthCodes[symbol], codeLengthLengths[symbol]);
                int extra = runLengthExtraBits(symbol);
                if (extra > 0)
                {
                    out.writeBits(entry >>> 8, extra);
                }
            }
            writeSymbols(canonicalCodes(litLengths), litLengths, canonicalCodes(distLengths), distLengths);
        }
    }

    private void writeSymbols(int[] litCodes, int[] litLengths, int[] distCodes, int[] distLengths)
    {
        BitWriter out = this.out;
        int[] symbols = this.symbols;
        for (int i = 0, count = this.symbolCount; i < count; i++)
        {
            int symbol = symbols[i];
            if (symbol < 256)
            {
                out.writeBits(litCodes[symbol], litLengths[symbol]);
            }
            else
            {
                int length = symbol >>> 16;
                int distance = symbol & 0xFFFF;
                int lengthCode = LENGTH_CODE[length];
                out.writeBits(litCodes[257 + lengthCode], litLengths[257 + lengthCode]);
                if (LENGTH_EXTRA[lengthCode] > 0)
                {
                    out.writeBits(length - LENGTH_BASE[lengthCode], LENGTH_EXTRA[lengthCode]);
                }
                int distCode = DIST_CODE[distance];
                out.writeBits(distCodes[distCode], distLengths[distCode]);
                if (DIST_EXTRA[distCode] > 0)
                {
                    out.writeBits(distance - DIST_BASE[distCode], DIST_EXTRA[distCode]);
                }
            }
        }
        out.writeBits(litCodes[END_OF_BLOCK], litLengths[END_OF_BLOCK]);
    }

    /**
     * Bits taken by stored blocks for {@code length} bytes, starting at bit position {@code position}: as many stored
     * blocks as needed, each of at most 65,535 bytes, and at least one. Only the position modulo 8 matters.
     */
    static long storedBits(long position, int length)
    {
        long bits = position;
        int remaining = length;
        do
        {
            int piece = Math.min(remaining, MAX_STORED);
            bits += 3;
            bits = (bits + 7) & ~7L;
            bits += 32 + (8L * piece);
            remaining -= piece;
        }
        while (remaining > 0);
        return bits - position;
    }

    private void writeStored(boolean last)
    {
        BitWriter out = this.out;
        int position = this.blockStart;
        int end = this.blockEnd;
        do
        {
            int piece = Math.min(end - position, MAX_STORED);
            boolean lastPiece = (position + piece == end);
            out.writeBits((last && lastPiece) ? 1 : 0, 1);
            out.writeBits(0, 2);
            out.alignToByte();
            out.writeBits(piece, 16);
            out.writeBits(~piece & 0xFFFF, 16);
            out.writeBytes(this.data, position, piece);
            position += piece;
        }
        while (position < end);
    }

    private static int lastNonZero(int[] lengths)
    {
        int i = lengths.length - 1;
        while ((i >= 0) && (lengths[i] == 0))
        {
            i--;
        }
        return i;
    }

    // Code lengths and codes

    /**
     * Code lengths for an alphabet with the given frequencies, at most {@code maxBits} long. If at most two symbols
     * occur, each that occurs gets length 1, and if fewer than two occur, the lowest-numbered symbols that do not
     * occur also get length 1, until two have it. Otherwise the lengths are optimal by package-merge, with symbols
     * sorted by frequency and then by symbol, and with a symbol placed before a package of equal weight. Either way
     * the code is complete.
     */
    static int[] codeLengths(int[] freq, int maxBits)
    {
        int size = freq.length;
        int[] lengths = new int[size];
        int n = 0;
        for (int f : freq)
        {
            if (f > 0)
            {
                n++;
            }
        }
        if (n <= 2)
        {
            int assigned = 0;
            for (int symbol = 0; symbol < size; symbol++)
            {
                if (freq[symbol] > 0)
                {
                    lengths[symbol] = 1;
                    assigned++;
                }
            }
            for (int symbol = 0; (symbol < size) && (assigned < 2); symbol++)
            {
                if (lengths[symbol] == 0)
                {
                    lengths[symbol] = 1;
                    assigned++;
                }
            }
            return lengths;
        }
        if (n > (1 << maxBits))
        {
            throw new IllegalArgumentException("Too many symbols for codes of at most " + maxBits + " bits: " + n);
        }

        // Symbols that occur, sorted by (frequency, symbol)
        long[] keys = new long[n];
        int k = 0;
        for (int symbol = 0; symbol < size; symbol++)
        {
            if (freq[symbol] > 0)
            {
                keys[k++] = ((long) freq[symbol] << 16) | symbol;
            }
        }
        Arrays.sort(keys);
        int[] sorted = new int[n];
        long[] leafWeights = new long[n];
        for (int i = 0; i < n; i++)
        {
            sorted[i] = (int) (keys[i] & 0xFFFF);
            leafWeights[i] = keys[i] >>> 16;
        }

        // The list at level maxBits holds the symbols; each shallower level merges the symbols with packages of pairs
        // from the level below. isLeaf[level][i] records which items are symbols.
        boolean[][] isLeaf = new boolean[maxBits + 1][];
        long[] weights = leafWeights.clone();
        int count = n;
        isLeaf[maxBits] = new boolean[n];
        Arrays.fill(isLeaf[maxBits], true);
        for (int level = maxBits - 1; level >= 1; level--)
        {
            int packages = count / 2;
            long[] merged = new long[n + packages];
            boolean[] leaf = new boolean[n + packages];
            int i = 0;
            int j = 0;
            int m = 0;
            while ((i < n) || (j < packages))
            {
                if ((j == packages) || ((i < n) && (leafWeights[i] <= weights[2 * j] + weights[(2 * j) + 1])))
                {
                    merged[m] = leafWeights[i++];
                    leaf[m++] = true;
                }
                else
                {
                    merged[m++] = weights[2 * j] + weights[(2 * j) + 1];
                    j++;
                }
            }
            weights = merged;
            count = m;
            isLeaf[level] = leaf;
        }

        // Select the first 2n - 2 items at level 1; the packages among the items selected at one level select the
        // first two items per package at the next. Symbols keep their sorted order in every list, so the symbols
        // selected at a level are the first ones in sorted order.
        int take = (2 * n) - 2;
        for (int level = 1; (level <= maxBits) && (take > 0); level++)
        {
            boolean[] leaf = isLeaf[level];
            int leaves = 0;
            for (int i = 0; i < take; i++)
            {
                if (leaf[i])
                {
                    leaves++;
                }
            }
            for (int i = 0; i < leaves; i++)
            {
                lengths[sorted[i]]++;
            }
            take = 2 * (take - leaves);
        }
        return lengths;
    }

    /**
     * Canonical Huffman codes for the given code lengths (RFC 1951, section 3.2.2), bit-reversed for writing least
     * significant bit first.
     */
    private static int[] canonicalCodes(int[] lengths)
    {
        int[] lengthCounts = new int[MAX_BITS + 1];
        for (int length : lengths)
        {
            lengthCounts[length]++;
        }
        lengthCounts[0] = 0;
        int[] nextCode = new int[MAX_BITS + 1];
        int code = 0;
        for (int bits = 1; bits <= MAX_BITS; bits++)
        {
            code = (code + lengthCounts[bits - 1]) << 1;
            nextCode[bits] = code;
        }
        int[] codes = new int[lengths.length];
        for (int symbol = 0; symbol < lengths.length; symbol++)
        {
            int length = lengths[symbol];
            if (length != 0)
            {
                codes[symbol] = Integer.reverse(nextCode[length]++) >>> (32 - length);
            }
        }
        return codes;
    }

    /**
     * Run-length encode the first {@code count} code lengths with symbols 16, 17, and 18, into entries of
     * symbol | (extra bits value << 8), returning the number of entries. Each maximal run of equal lengths is encoded
     * on its own. A run of zeros takes an 18 of min(run, 138) while at least 11 remain, then a 17 if at least 3
     * remain, then single zeros. A run of another length writes the length once, then a 16 of min(run, 6) while at
     * least 3 remain, then single lengths.
     */
    static int runLengthEncode(int[] lengths, int count, int[] entries)
    {
        int entryCount = 0;
        int i = 0;
        while (i < count)
        {
            int value = lengths[i];
            int run = 1;
            while ((i + run < count) && (lengths[i + run] == value))
            {
                run++;
            }
            int remaining = run;
            if (value == 0)
            {
                while (remaining >= 11)
                {
                    int piece = Math.min(remaining, 138);
                    entries[entryCount++] = 18 | ((piece - 11) << 8);
                    remaining -= piece;
                }
                if (remaining >= 3)
                {
                    entries[entryCount++] = 17 | ((remaining - 3) << 8);
                    remaining = 0;
                }
            }
            else
            {
                entries[entryCount++] = value;
                remaining--;
                while (remaining >= 3)
                {
                    int piece = Math.min(remaining, 6);
                    entries[entryCount++] = 16 | ((piece - 3) << 8);
                    remaining -= piece;
                }
            }
            while (remaining > 0)
            {
                entries[entryCount++] = value;
                remaining--;
            }
            i += run;
        }
        return entryCount;
    }

    private static int runLengthExtraBits(int symbol)
    {
        switch (symbol)
        {
            case 16:
            {
                return 2;
            }
            case 17:
            {
                return 3;
            }
            case 18:
            {
                return 7;
            }
            default:
            {
                return 0;
            }
        }
    }

    // Output

    /**
     * Bits packed least significant first, as RFC 1951 specifies.
     */
    private static final class BitWriter
    {
        private byte[] buffer;
        private int size = 0;
        private long bits = 0;
        private int bitCount = 0;

        private BitWriter(int capacity)
        {
            this.buffer = new byte[capacity];
        }

        private long bitPosition()
        {
            return (8L * this.size) + this.bitCount;
        }

        private void writeBits(int value, int count)
        {
            this.bits |= ((long) value) << this.bitCount;
            this.bitCount += count;
            if (this.bitCount >= 32)
            {
                ensureCapacity(4);
                byte[] b = this.buffer;
                int s = this.size;
                long v = this.bits;
                b[s] = (byte) v;
                b[s + 1] = (byte) (v >>> 8);
                b[s + 2] = (byte) (v >>> 16);
                b[s + 3] = (byte) (v >>> 24);
                this.size = s + 4;
                this.bits = v >>> 32;
                this.bitCount -= 32;
            }
        }

        /**
         * Write out every complete byte, then the last partial byte, if any, padded with zero bits.
         */
        private void alignToByte()
        {
            ensureCapacity(8);
            while (this.bitCount > 0)
            {
                this.buffer[this.size++] = (byte) this.bits;
                this.bits >>>= 8;
                this.bitCount = Math.max(0, this.bitCount - 8);
            }
            this.bits = 0;
        }

        private void writeBytes(byte[] bytes, int offset, int length)
        {
            alignToByte();
            ensureCapacity(length);
            System.arraycopy(bytes, offset, this.buffer, this.size, length);
            this.size += length;
        }

        private void ensureCapacity(int extra)
        {
            if (this.size + extra > this.buffer.length)
            {
                this.buffer = Arrays.copyOf(this.buffer, Math.max(this.size + extra, this.buffer.length * 2));
            }
        }

        private byte[] toByteArray()
        {
            return Arrays.copyOf(this.buffer, this.size);
        }
    }
}
