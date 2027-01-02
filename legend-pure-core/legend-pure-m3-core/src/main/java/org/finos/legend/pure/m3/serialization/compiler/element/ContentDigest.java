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
 * implementations compute. A digest with another definition, such as those in {@link ConsistencyDigests}, which leave
 * source information out, needs a prefix of its own. The prefix is hashed, not stored, so whatever stores a digest
 * should record which one it is.
 */
public final class ContentDigest
{
    private static final String PREFIX = "pelt-content-1";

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
        return PrefixedDigest.compute(PREFIX, writer -> DigestEncoder.encode(writer, element));
    }
}
