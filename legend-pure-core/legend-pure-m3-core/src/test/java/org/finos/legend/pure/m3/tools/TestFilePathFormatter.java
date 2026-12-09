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

package org.finos.legend.pure.m3.tools;

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.ImmutableList;
import org.eclipse.collections.api.list.MutableList;
import org.finos.legend.pure.m3.tools.FilePathFormatter.LengthUnit;
import org.finos.legend.pure.m3.tools.FilePathFormatter.OverageHashFunction;
import org.junit.Assert;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Random;

public class TestFilePathFormatter
{
    // Hashes the overage to its length in chars, so that a file name shows how much was cut off
    private static final OverageHashFunction OVERAGE_LENGTH = (string, start, end) -> end - start;

    private static final String E_ACUTE = "\u00E9";
    private static final String CJK = "\u4E2D";
    private static final String PAIR = "\uD802\uDF00";
    private static final String HIGH = "\uD801";
    private static final String LOW = "\uDC00";

    @Test
    public void testInvalidSettings()
    {
        Assert.assertThrows(NullPointerException.class, () -> new FilePathFormatter(126, null, 32, OVERAGE_LENGTH));
        Assert.assertThrows(NullPointerException.class, () -> new FilePathFormatter(126, LengthUnit.UTF8_BYTES, 32, null));
        Assert.assertEquals("Hash radix must be from 2 to 36: 1", Assert.assertThrows(IllegalArgumentException.class, () -> new FilePathFormatter(126, LengthUnit.UTF8_BYTES, 1, OVERAGE_LENGTH)).getMessage());
        Assert.assertEquals("Hash radix must be from 2 to 36: 37", Assert.assertThrows(IllegalArgumentException.class, () -> new FilePathFormatter(126, LengthUnit.UTF8_BYTES, 37, OVERAGE_LENGTH)).getMessage());
        Assert.assertEquals("Maximum name length must be at least the hash length (13): 12", Assert.assertThrows(IllegalArgumentException.class, () -> new FilePathFormatter(12, LengthUnit.UTF16_CODE_UNITS, 32, OVERAGE_LENGTH)).getMessage());
        Assert.assertEquals("Maximum name length must be at least the hash length (64): 63", Assert.assertThrows(IllegalArgumentException.class, () -> new FilePathFormatter(63, LengthUnit.UTF8_BYTES, 2, OVERAGE_LENGTH)).getMessage());

        // The smallest maximum length leaves room for the hash alone
        FilePathFormatter smallest = new FilePathFormatter(13, LengthUnit.UTF16_CODE_UNITS, 32, OVERAGE_LENGTH);
        Assert.assertEquals("abcdefghijklm", smallest.getFilePathName("abcdefghijklm"));
        Assert.assertEquals("000000000000e", smallest.getFilePathName("abcdefghijklmn"));
        Assert.assertEquals("000000000000e", smallest.getFilePathName(LOW + "abcdefghijklm"));
    }

    @Test
    public void testHashDigits()
    {
        assertHashDigits(2, "1111111111111111111111111111111111111111111111111111111111111111");
        assertHashDigits(16, "ffffffffffffffff");
        assertHashDigits(32, "fvvvvvvvvvvvv");
        assertHashDigits(36, "3w5e11264sgsf");
    }

    private void assertHashDigits(int radix, String largest)
    {
        String name = repeat("a", 101);
        String kept = name.substring(0, 100 - largest.length());
        Assert.assertEquals(kept + largest, new FilePathFormatter(100, LengthUnit.UTF16_CODE_UNITS, radix, (string, start, end) -> -1L).getFilePathName(name));
        Assert.assertEquals(kept + repeat("0", largest.length() - 1) + "1", new FilePathFormatter(100, LengthUnit.UTF8_BYTES, radix, (string, start, end) -> 1L).getFilePathName(name));
    }

    @Test
    public void testHashFunctionGetsOverage()
    {
        String name = repeat("abcdefghij", 13);
        MutableList<String> overages = Lists.mutable.empty();
        FilePathFormatter formatter = new FilePathFormatter(126, LengthUnit.UTF16_CODE_UNITS, 32, (string, start, end) ->
        {
            overages.add(string.substring(start, end));
            return 1L;
        });
        Assert.assertEquals("pkg/" + name.substring(0, 108) + "0000000000001.pelt", formatter.toFilePath("pkg::" + name, "::", "/", ".pelt"));
        Assert.assertEquals(Lists.mutable.with(name.substring(108)), overages);
        overages.clear();
        Assert.assertEquals("pkg\\" + name.substring(0, 108) + "0000000000001.pelt", formatter.toFilePath(new StringBuilder(), "pkg::" + name, "::", "\\", ".pelt").toString());
        Assert.assertEquals(Lists.mutable.with(name.substring(108)), overages);
        overages.clear();
        Assert.assertEquals(name.substring(0, 113) + "0000000000001", formatter.appendFilePathName(new StringBuilder(), "xx" + name + "yy", 2, 132).toString());
        Assert.assertEquals(Lists.mutable.with(name.substring(113)), overages);

        // Names that fit are not hashed
        overages.clear();
        Assert.assertEquals("pkg/Short.pelt", formatter.toFilePath("pkg::Short", "::", "/", ".pelt"));
        Assert.assertEquals(Lists.mutable.empty(), overages);
    }

    @Test
    public void testUtf16CodeUnits()
    {
        FilePathFormatter formatter = new FilePathFormatter(20, LengthUnit.UTF16_CODE_UNITS, 32, OVERAGE_LENGTH);

        String fits = "abcdefghijklmnopqrst";
        Assert.assertSame(fits, formatter.getFilePathName(fits));
        Assert.assertEquals("abcdefg000000000000e", formatter.getFilePathName(fits + "u"));
        Assert.assertEquals("abcdefghijklmnop.ext", formatter.getFilePathName("abcdefghijklmnop", ".ext"));
        Assert.assertEquals("abc000000000000e.ext", formatter.getFilePathName("abcdefghijklmnopq", ".ext"));
        Assert.assertEquals("cdefghijklmnopqrstuv", formatter.getFilePathName("abcdefghijklmnopqrstuvwxyz", 2, 22));
        Assert.assertEquals("cdefghi000000000000e", formatter.getFilePathName("abcdefghijklmnopqrstuvwxyz", 2, 23));

        // The cut never splits a surrogate pair, but unpaired surrogates are code points of their own
        Assert.assertEquals("abcdef000000000000h", formatter.getFilePathName("abcdef" + PAIR + "ghijklmnopqrstu"));
        Assert.assertEquals("abcde" + PAIR + "000000000000f", formatter.getFilePathName("abcde" + PAIR + "ghijklmnopqrstu"));
        Assert.assertEquals("abcdef" + HIGH + "000000000000f", formatter.getFilePathName("abcdef" + HIGH + "ghijklmnopqrstu"));
        Assert.assertEquals("abcdef" + LOW + "000000000000f", formatter.getFilePathName("abcdef" + LOW + "ghijklmnopqrstu"));

        // The extension is never cut
        Assert.assertEquals("abc.abcdefg", formatter.getFilePathName("abc", ".abcdefg"));
        Assert.assertEquals("File extension exceeds the limit of 7 characters: .abcdefg", Assert.assertThrows(IllegalArgumentException.class, () -> formatter.getFilePathName("abcdefghijklm", ".abcdefg")).getMessage());
    }

    @Test
    public void testUtf8Bytes()
    {
        FilePathFormatter formatter = new FilePathFormatter(255, LengthUnit.UTF8_BYTES, 32, OVERAGE_LENGTH);

        // One byte per char
        assertFitsUtf8(formatter, repeat("a", 255), 255);
        Assert.assertEquals(repeat("a", 242) + "000000000000e", formatter.getFilePathName(repeat("a", 256)));

        // Two bytes per char
        assertFitsUtf8(formatter, repeat(E_ACUTE, 127), 254);
        Assert.assertEquals(repeat(E_ACUTE, 121) + "0000000000007", formatter.getFilePathName(repeat(E_ACUTE, 128)));

        // Three bytes per char: 86 chars are too many, though far fewer than 255
        assertFitsUtf8(formatter, repeat(CJK, 85), 255);
        Assert.assertEquals(repeat(CJK, 80) + "0000000000006", formatter.getFilePathName(repeat(CJK, 86)));

        // Four bytes per surrogate pair, which the cut never splits
        assertFitsUtf8(formatter, repeat(PAIR, 63), 252);
        Assert.assertEquals(repeat(PAIR, 60) + "0000000000008", formatter.getFilePathName(repeat(PAIR, 64)));

        // Unpaired surrogates take three bytes each
        String highs = repeat(HIGH, 85);
        Assert.assertSame(highs, formatter.getFilePathName(highs));
        Assert.assertEquals(repeat(HIGH, 80) + "0000000000006", formatter.getFilePathName(repeat(HIGH, 86)));
        String lows = repeat(LOW, 85);
        Assert.assertSame(lows, formatter.getFilePathName(lows));
        Assert.assertEquals(repeat(LOW, 80) + "0000000000006", formatter.getFilePathName(repeat(LOW, 86)));

        // Mixed, where the number of chars does not settle whether a name fits
        assertFitsUtf8(formatter, repeat("a", 200) + repeat(CJK, 18), 254);
        Assert.assertEquals(repeat("a", 200) + repeat(CJK, 14) + "0000000000005", formatter.getFilePathName(repeat("a", 200) + repeat(CJK, 19)));

        // The extension is measured in bytes too, and never cut
        String extension = "." + E_ACUTE + "t" + E_ACUTE;
        Assert.assertEquals(repeat("a", 249) + extension, formatter.getFilePathName(repeat("a", 249), extension));
        Assert.assertEquals(repeat("a", 236) + "000000000000e" + extension, formatter.getFilePathName(repeat("a", 250), extension));
        String longExtension = "." + repeat(E_ACUTE, 121);
        Assert.assertEquals("a" + longExtension, formatter.getFilePathName("a", longExtension));
        Assert.assertEquals("File extension exceeds the limit of 242 UTF-8 bytes: " + longExtension, Assert.assertThrows(IllegalArgumentException.class, () -> formatter.getFilePathName(repeat("a", 13), longExtension)).getMessage());
    }

    private void assertFitsUtf8(FilePathFormatter formatter, String name, int byteCount)
    {
        Assert.assertEquals(byteCount, name.getBytes(StandardCharsets.UTF_8).length);
        Assert.assertSame(name, formatter.getFilePathName(name));
    }

    @Test
    public void testUtf8BytesMatchUtf16CodeUnitsForAscii()
    {
        // In ASCII, every char is one byte, so the two units give the same names
        FilePathFormatter utf16 = new FilePathFormatter(126, LengthUnit.UTF16_CODE_UNITS, 32, FilePathTools::hashOverage);
        FilePathFormatter utf8 = new FilePathFormatter(126, LengthUnit.UTF8_BYTES, 32, FilePathTools::hashOverage);
        Random random = new Random(20261210L);
        ImmutableList<String> extensions = Lists.immutable.with("", ".pelt", ".pmf");
        for (int i = 0; i < 10_000; i++)
        {
            StringBuilder builder = new StringBuilder();
            for (int segments = 1 + random.nextInt(3), s = 0; s < segments; s++)
            {
                if (s > 0)
                {
                    builder.append("::");
                }
                for (int n = random.nextInt(300); n > 0; n--)
                {
                    builder.append((char) (' ' + random.nextInt(95)));
                }
            }
            String path = builder.toString();
            String extension = extensions.get(random.nextInt(extensions.size()));
            Assert.assertEquals(path, utf16.toFilePath(path, "::", "/", extension), utf8.toFilePath(path, "::", "/", extension));
        }
    }

    @Test
    public void testRandomNames()
    {
        ImmutableList<String> pieces = Lists.immutable.with("a", "Z", "_", E_ACUTE, "\u07FF", "\u0800", CJK, "\uFFFD", PAIR, "\uDBFF\uDFFF", HIGH, LOW);
        ImmutableList<String> extensions = Lists.immutable.with("", ".pelt", "." + E_ACUTE);
        Random random = new Random(20261210L);
        for (LengthUnit unit : LengthUnit.values())
        {
            for (int maxLength : new int[]{13, 14, 20, 50, 126, 255})
            {
                FilePathFormatter formatter = new FilePathFormatter(maxLength, unit, 32, FilePathTools::hashOverage);
                for (int i = 0; i < 2_000; i++)
                {
                    StringBuilder builder = new StringBuilder();
                    for (int n = random.nextInt(maxLength + 1); n > 0; n--)
                    {
                        builder.append(pieces.get(random.nextInt(pieces.size())));
                    }
                    String name = builder.toString();
                    String extension = (random.nextInt(4) == 0) ? null : extensions.get(random.nextInt(extensions.size()));
                    assertRandomName(formatter, unit, maxLength, name, extension);
                }
            }
        }
    }

    private void assertRandomName(FilePathFormatter formatter, LengthUnit unit, int maxLength, String name, String extension)
    {
        String message = unit + ", " + maxLength + ", " + escape(name) + ", " + extension;
        String ext = (extension == null) ? "" : extension;
        int extensionLength = length(unit, ext);
        if ((length(unit, name) + extensionLength) <= maxLength)
        {
            Assert.assertEquals(message, name + ext, formatter.getFilePathName(name, extension));
            return;
        }
        if (extensionLength > (maxLength - 13))
        {
            Assert.assertThrows(message, IllegalArgumentException.class, () -> formatter.getFilePathName(name, extension));
            return;
        }

        // The longest part of whole code points that leaves room for the hash and extension
        int cut = 0;
        int cutLength = 0;
        while (cut < name.length())
        {
            int next = name.offsetByCodePoints(cut, 1);
            int codePointLength = length(unit, name.substring(cut, next));
            if ((cutLength + codePointLength + 13 + extensionLength) > maxLength)
            {
                break;
            }
            cutLength += codePointLength;
            cut = next;
        }
        String hash = Long.toUnsignedString(FilePathTools.hashOverage(name, cut, name.length()), 32);
        String expected = name.substring(0, cut) + repeat("0", 13 - hash.length()) + hash + ext;
        String actual = formatter.getFilePathName(name, extension);
        Assert.assertEquals(message, expected, actual);
        Assert.assertTrue(message, length(unit, actual) <= maxLength);
    }

    // A length computed from code points, independently of the formatter's
    private static int length(LengthUnit unit, String string)
    {
        if (unit == LengthUnit.UTF16_CODE_UNITS)
        {
            return string.length();
        }
        int length = string.codePoints().map(cp -> (cp < 0x80) ? 1 : ((cp < 0x800) ? 2 : ((cp < 0x10000) ? 3 : 4))).sum();
        if (string.codePoints().noneMatch(cp -> (cp >= Character.MIN_SURROGATE) && (cp <= Character.MAX_SURROGATE)))
        {
            // Without unpaired surrogates, the length is that of the JDK's encoding
            Assert.assertEquals(string.getBytes(StandardCharsets.UTF_8).length, length);
        }
        return length;
    }

    private static String escape(String string)
    {
        StringBuilder builder = new StringBuilder(string.length());
        string.chars().forEach(c -> builder.append((c < 0x80) ? String.valueOf((char) c) : String.format(Locale.ROOT, "U+%04X", c)));
        return builder.toString();
    }

    private static String repeat(String string, int count)
    {
        StringBuilder builder = new StringBuilder(string.length() * count);
        for (int i = 0; i < count; i++)
        {
            builder.append(string);
        }
        return builder.toString();
    }
}
