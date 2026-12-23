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

package org.finos.legend.pure.m3.serialization.compiler.element;

import org.finos.legend.pure.m4.serialization.Writer;
import org.finos.legend.pure.m4.serialization.binary.BinaryWriters;

import java.io.BufferedOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * The content digest of a concrete element: the SHA-256 hash of a fixed prefix and the {@link DigestEncoder digest
 * encoding} of the element's serializable form.
 * <p>
 * The digest depends on nothing but the form, so it is the same whatever serializer extension and string index versions
 * wrote the element's file. It covers everything in the form, including source information and the reference id version,
 * so digests of forms with different reference id versions always differ. It does not cover back references from other
 * elements, which are not part of the form.
 * <p>
 * The definition is frozen, since digests may be stored and compared with digests that other releases or other
 * implementations compute. A digest with another definition, such as one that leaves source information out, needs a
 * prefix of its own. The prefix is hashed, not stored, so whatever stores a digest should record which one it is.
 */
public final class ContentDigest
{
    private static final byte[] PREFIX = "pelt-content-1".getBytes(StandardCharsets.US_ASCII);

    private ContentDigest()
    {
    }

    /**
     * Compute the content digest of a concrete element.
     *
     * @param element serializable form of the element
     * @return content digest (32 bytes)
     * @throws IllegalArgumentException if the form holds a Float that is not canonical or a string that is not
     *                                  well-formed
     */
    public static byte[] compute(SerializableConcreteElement element)
    {
        MessageDigest digest = newSHA256();
        digest.update(PREFIX);
        digest.update((byte) 0);
        try (Writer writer = BinaryWriters.newBinaryWriter(new BufferedOutputStream(new DigestStream(digest))))
        {
            DigestEncoder.encode(writer, element);
        }
        return digest.digest();
    }

    private static MessageDigest newSHA256()
    {
        try
        {
            return MessageDigest.getInstance("SHA-256");
        }
        catch (NoSuchAlgorithmException e)
        {
            // every Java platform must support SHA-256
            throw new IllegalStateException(e);
        }
    }

    private static class DigestStream extends OutputStream
    {
        private final MessageDigest digest;

        private DigestStream(MessageDigest digest)
        {
            this.digest = digest;
        }

        @Override
        public void write(int b)
        {
            this.digest.update((byte) b);
        }

        @Override
        public void write(byte[] bytes, int offset, int length)
        {
            this.digest.update(bytes, offset, length);
        }
    }
}
