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

package org.finos.legend.pure.m3.serialization.compiler.element;

import org.finos.legend.pure.m4.serialization.Writer;
import org.finos.legend.pure.m4.serialization.binary.BinaryWriters;

import java.io.BufferedOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.function.Consumer;

/**
 * The SHA-256 hash of a prefix, a zero byte, and some content. Each kind of digest has a prefix of its own, so digests of
 * different kinds differ even if their content is the same.
 */
final class PrefixedDigest
{
    private PrefixedDigest()
    {
    }

    /**
     * Compute a digest.
     *
     * @param prefix        ASCII prefix
     * @param contentWriter function that writes the content to be hashed
     * @return digest (32 bytes)
     */
    static byte[] compute(String prefix, Consumer<? super Writer> contentWriter)
    {
        MessageDigest digest = newSHA256();
        digest.update(prefix.getBytes(StandardCharsets.US_ASCII));
        digest.update((byte) 0);
        try (Writer writer = BinaryWriters.newBinaryWriter(new BufferedOutputStream(new DigestStream(digest))))
        {
            contentWriter.accept(writer);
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
