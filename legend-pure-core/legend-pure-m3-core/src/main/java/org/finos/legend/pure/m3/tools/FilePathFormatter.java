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

import org.finos.legend.pure.m4.tools.SafeAppendable;

import java.util.Objects;

/**
 * Converts strings to file paths and file names, keeping each file name within a length limit. A name too long to
 * fit is cut, and the part cut off, its overage, is replaced by a hash of it, so that names that differ only in their
 * overage are unlikely to share a file name.
 * <p>
 * An instance is immutable and thread-safe. Its settings, all required, are:
 * <ul>
 *     <li>the maximum length of a file name, extension included;</li>
 *     <li>the unit of that length, UTF-16 code units or UTF-8 bytes;</li>
 *     <li>the radix in which the hash is written; and</li>
 *     <li>the hash function for the overage.</li>
 * </ul>
 * <p>
 * The rest is fixed. A name that fits, with its extension, is kept whole. A name that does not is cut so that the
 * part kept, the hash, and the extension fit, keeping the longest part that does without splitting a code point: a
 * surrogate pair is never split. The hash is written in lowercase digits as an unsigned value, left-padded with
 * {@code 0} to the number of digits of the largest unsigned 64-bit value in the radix. The extension is never cut.
 * <p>
 * Names are measured as given: an instance does not normalize them. A caller that needs names in a normalization form
 * applies it first.
 * <p>
 * Whatever stores the names an instance makes depends on them, such as a file format whose readers find files by
 * computing their names. So what given settings make must never change: new behavior comes only with new settings. A
 * caller that stores names should pin them in its own tests.
 */
public final class FilePathFormatter
{
    private final int maxNameLength;
    private final LengthUnit lengthUnit;
    private final int hashRadix;
    private final int hashLength;
    private final OverageHashFunction hashFunction;

    /**
     * Create a formatter with the given settings. Choose a maximum length with a margin below the file systems'
     * limits: those limits are not all documented, and names may be encoded, normalized, or copied by software that
     * the caller does not control.
     *
     * @param maxNameLength maximum length of a file name, extension included, in {@code lengthUnit}; no less than the
     *                      number of digits of the hash
     * @param lengthUnit    unit of length
     * @param hashRadix     radix in which the hash is written, from {@link Character#MIN_RADIX} to
     *                      {@link Character#MAX_RADIX}
     * @param hashFunction  hash function for the overage of names that are too long
     * @throws IllegalArgumentException if the radix is out of range, or the maximum length is too small
     */
    public FilePathFormatter(int maxNameLength, LengthUnit lengthUnit, int hashRadix, OverageHashFunction hashFunction)
    {
        this.lengthUnit = Objects.requireNonNull(lengthUnit, "length unit");
        this.hashFunction = Objects.requireNonNull(hashFunction, "hash function");
        if ((hashRadix < Character.MIN_RADIX) || (hashRadix > Character.MAX_RADIX))
        {
            throw new IllegalArgumentException("Hash radix must be from " + Character.MIN_RADIX + " to " + Character.MAX_RADIX + ": " + hashRadix);
        }
        this.hashRadix = hashRadix;
        this.hashLength = Long.toUnsignedString(-1L, hashRadix).length();
        if (maxNameLength < this.hashLength)
        {
            throw new IllegalArgumentException("Maximum name length must be at least the hash length (" + this.hashLength + "): " + maxNameLength);
        }
        this.maxNameLength = maxNameLength;
    }

    /**
     * Convert the given string to a file path by splitting on the given delimiter and using the given file system
     * separator. If provided, the file extension will be appended at the end. See
     * {@link #appendFilePathName(Appendable, String, int, int, String)} for more details on how file names are
     * processed.
     *
     * @param string      string
     * @param delimiter   delimiter to split string on
     * @param fsSeparator file system separator
     * @param extension   optional file extension
     * @return string converted to file path
     */
    public String toFilePath(String string, String delimiter, String fsSeparator, String extension)
    {
        return toFilePath(new StringBuilder(string.length() + ((extension == null) ? 0 : extension.length())), string, delimiter, fsSeparator, extension).toString();
    }

    /**
     * Convert the given string to a file path by splitting on the given delimiter and using the given file system
     * separator. If provided, the file extension will be appended at the end. See
     * {@link #appendFilePathName(Appendable, String, int, int, String)} for more details on how file names are
     * processed.
     *
     * @param appendable  appendable
     * @param string      string
     * @param delimiter   delimiter to split string on
     * @param fsSeparator file system separator
     * @param extension   optional file extension
     * @param <T>         appendable type
     * @return supplied appendable
     */
    public <T extends Appendable> T toFilePath(T appendable, String string, String delimiter, String fsSeparator, String extension)
    {
        SafeAppendable safeAppendable = SafeAppendable.wrap(appendable);
        int delimiterLen = delimiter.length();
        int start = 0;
        int end;
        while ((end = string.indexOf(delimiter, start)) != -1)
        {
            appendFilePathName(safeAppendable, string, start, end, null).append(fsSeparator);
            start = end + delimiterLen;
        }
        appendFilePathName(safeAppendable, string, start, string.length(), extension);
        return appendable;
    }

    public String getFilePathName(String name)
    {
        return getFilePathName(name, null);
    }

    public String getFilePathName(String name, String extension)
    {
        int extensionLength = getExtensionLength(extension);
        if (fits(name, 0, name.length(), extensionLength))
        {
            return (extension == null) ? name : (name + extension);
        }
        return getCutFilePathName(name, 0, name.length(), extension, extensionLength);
    }

    public String getFilePathName(String string, int start, int end)
    {
        return getFilePathName(string, start, end, null);
    }

    public String getFilePathName(String string, int start, int end, String extension)
    {
        int extensionLength = getExtensionLength(extension);
        if (fits(string, start, end, extensionLength))
        {
            String name = string.substring(start, end);
            return (extension == null) ? name : (name + extension);
        }
        return getCutFilePathName(string, start, end, extension, extensionLength);
    }

    private String getCutFilePathName(String string, int start, int end, String extension, int extensionLength)
    {
        StringBuilder builder = new StringBuilder(Math.min(this.maxNameLength, (end - start) + ((extension == null) ? 0 : extension.length())));
        appendCutFilePathName(SafeAppendable.wrap(builder), string, start, end, extension, extensionLength);
        return builder.toString();
    }

    public <T extends Appendable> T appendFilePathName(T appendable, String name)
    {
        return appendFilePathName(appendable, name, 0, name.length(), null);
    }

    public <T extends Appendable> T appendFilePathName(T appendable, String name, String extension)
    {
        return appendFilePathName(appendable, name, 0, name.length(), extension);
    }

    public <T extends Appendable> T appendFilePathName(T appendable, String string, int start, int end)
    {
        return appendFilePathName(appendable, string, start, end, null);
    }

    /**
     * Append a portion of a string to an {@link Appendable} as a file name. If the name and extension together exceed
     * the maximum length, the name is cut, as the class documentation describes, and the overage is replaced by its
     * hash. The extension, if provided, is never cut. If the name has to be cut and the extension leaves no room for
     * the hash, an {@link IllegalArgumentException} is thrown.
     *
     * @param appendable target appendable
     * @param string     source string
     * @param start      start index (inclusive)
     * @param end        end index (exclusive)
     * @param extension  optional file extension
     * @param <T>        appendable type
     * @return given appendable
     * @throws IllegalArgumentException if the extension is too long
     */
    public <T extends Appendable> T appendFilePathName(T appendable, String string, int start, int end, String extension)
    {
        appendFilePathName(SafeAppendable.wrap(appendable), string, start, end, extension);
        return appendable;
    }

    private SafeAppendable appendFilePathName(SafeAppendable appendable, String string, int start, int end, String extension)
    {
        int extensionLength = getExtensionLength(extension);
        if (fits(string, start, end, extensionLength))
        {
            appendable.append(string, start, end);
            return (extension == null) ? appendable : appendable.append(extension);
        }
        return appendCutFilePathName(appendable, string, start, end, extension, extensionLength);
    }

    private SafeAppendable appendCutFilePathName(SafeAppendable appendable, String string, int start, int end, String extension, int extensionLength)
    {
        int maxCutLength = this.maxNameLength - this.hashLength;
        if (extensionLength > maxCutLength)
        {
            throw new IllegalArgumentException("File extension exceeds the limit of " + maxCutLength + " " + this.lengthUnit.description + ": " + extension);
        }
        int overageStart = this.lengthUnit.cut(string, start, end, maxCutLength - extensionLength);
        appendable.append(string, start, overageStart);
        String hash = Long.toUnsignedString(this.hashFunction.hash(string, overageStart, end), this.hashRadix);
        for (int i = hash.length(); i < this.hashLength; i++)
        {
            appendable.append('0');
        }
        appendable.append(hash);
        return (extension == null) ? appendable : appendable.append(extension);
    }

    private int getExtensionLength(String extension)
    {
        return (extension == null) ? 0 : this.lengthUnit.length(extension);
    }

    private boolean fits(String string, int start, int end, int extensionLength)
    {
        return (extensionLength <= this.maxNameLength) && this.lengthUnit.fits(string, start, end, this.maxNameLength - extensionLength);
    }

    // The number of chars of the code point at index i of string, whose range ends at end: 2 for a surrogate pair, or
    // else 1
    private static int getCharCount(String string, int i, int end)
    {
        return (Character.isHighSurrogate(string.charAt(i)) && ((i + 1) < end) && Character.isLowSurrogate(string.charAt(i + 1))) ? 2 : 1;
    }

    // The number of UTF-8 bytes of a code point that starts with c and takes charCount chars
    private static int getUtf8ByteCount(char c, int charCount)
    {
        return (charCount == 2) ? 4 : ((c < 0x80) ? 1 : ((c < 0x800) ? 2 : 3));
    }

    /**
     * The unit in which the length of a file name is measured.
     */
    public enum LengthUnit
    {
        /**
         * UTF-16 code units, or Java {@code char}s. A code point beyond U+FFFF, a surrogate pair, takes two.
         */
        UTF16_CODE_UNITS("characters")
        {
            @Override
            int length(String string)
            {
                return string.length();
            }

            @Override
            boolean fits(String string, int start, int end, int maxLength)
            {
                return (end - start) <= maxLength;
            }

            @Override
            int cut(String string, int start, int end, int maxLength)
            {
                int cut = start + maxLength;
                return ((cut > start) && (getCharCount(string, cut - 1, end) == 2)) ? (cut - 1) : cut;
            }
        },

        /**
         * UTF-8 bytes: one for each code point up to U+007F, two up to U+07FF, three up to U+FFFF, and four beyond. An
         * unpaired surrogate counts as three, its length in generalized UTF-8, which is never fewer than an encoder
         * writes for it: Java's writes {@code ?}, one byte.
         */
        UTF8_BYTES("UTF-8 bytes")
        {
            @Override
            int length(String string)
            {
                long length = 0;
                for (int i = 0, end = string.length(), charCount; i < end; i += charCount)
                {
                    charCount = getCharCount(string, i, end);
                    length += getUtf8ByteCount(string.charAt(i), charCount);
                }
                return (int) Math.min(length, Integer.MAX_VALUE);
            }

            @Override
            boolean fits(String string, int start, int end, int maxLength)
            {
                // Each char takes one to three bytes, so the number of chars alone settles most names, with no scan
                int chars = end - start;
                return (chars <= maxLength) && ((chars <= (maxLength / 3)) || (cut(string, start, end, maxLength) == end));
            }

            @Override
            int cut(String string, int start, int end, int maxLength)
            {
                for (int i = start, length = 0, charCount, byteCount; i < end; i += charCount, length += byteCount)
                {
                    charCount = getCharCount(string, i, end);
                    byteCount = getUtf8ByteCount(string.charAt(i), charCount);
                    if (byteCount > (maxLength - length))
                    {
                        return i;
                    }
                }
                return end;
            }
        };

        private final String description;

        LengthUnit(String description)
        {
            this.description = description;
        }

        // The length of string, or Integer.MAX_VALUE if it is longer
        abstract int length(String string);

        // Whether string from start (inclusive) to end (exclusive) takes no more than maxLength
        abstract boolean fits(String string, int start, int end, int maxLength);

        // The end of the longest part of string from start that takes no more than maxLength without splitting a code
        // point, where string from start to end takes more than maxLength, and maxLength is not negative
        abstract int cut(String string, int start, int end, int maxLength);
    }

    /**
     * A hash function for the overage of a name too long to be a file name: the part of the name that the file name
     * drops, from {@code start} (inclusive) to {@code end} (exclusive) of {@code string}.
     */
    @FunctionalInterface
    public interface OverageHashFunction
    {
        long hash(String string, int start, int end);
    }
}
