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

import org.eclipse.collections.api.map.MapIterable;
import org.finos.legend.pure.m4.serialization.grammar.StringEscape;
import org.finos.legend.pure.m4.tools.TextTools;

import java.util.Arrays;

/**
 * Digests for finding out whether a module has changed since another module was compiled against it. They leave out
 * source information, so a change that only moves an element to other lines of its source does not change its digest.
 * Moving it to another source or section can, since expressions refer to the imports of their section, by a name made from
 * the name of the source and the number of the section. For a digest of everything in an element, see
 * {@link ContentDigest}.
 * <ul>
 *   <li>The digest of an element is the first 16 bytes of the SHA-256 hash of the prefix {@code pelt-ecd-1}, a zero byte,
 *       and the {@link DigestEncoder digest encoding} of the element's serializable form without source information.</li>
 *   <li>The digest of a module is the SHA-256 hash of the prefix {@code pelt-mcd-1}, a zero byte, and, for each element of
 *       the module in order of path, the path and the digest of the element. The path is written as the digest encoding
 *       writes strings: the number of its UTF-8 bytes, as four bytes, and then the bytes. Paths are in the order of their
 *       UTF-16 code units, as in the module's manifest.</li>
 * </ul>
 * Like content digests, these do not depend on the serializer extension and string index versions that wrote the files of
 * the elements. Reference ids are content, so a module that is compiled again with another reference id version has other
 * digests. The digest of a module covers only its own elements, and not the modules that it depends on.
 * <p>
 * Both definitions are frozen, since digests may be stored and compared with digests that other releases or other
 * implementations compute. Another definition needs another prefix. The prefix is hashed, not stored, so whatever stores
 * a digest should record which one it is.
 */
public final class ConsistencyDigests
{
    private static final String ELEMENT_PREFIX = "pelt-ecd-1";
    private static final String MODULE_PREFIX = "pelt-mcd-1";

    private static final int ELEMENT_DIGEST_LENGTH = 16;

    private ConsistencyDigests()
    {
    }

    /**
     * Compute the digest of a concrete element, without its source information.
     *
     * @param element serializable form of the element
     * @return element digest (16 bytes)
     * @throws IllegalArgumentException if the form holds a Float that is not canonical or, outside its source
     *                                  information, a string that is not well-formed
     */
    public static byte[] computeElementDigest(SerializableConcreteElement element)
    {
        byte[] digest = PrefixedDigest.compute(ELEMENT_PREFIX, writer -> DigestEncoder.encodeWithoutSourceInformation(writer, element));
        return Arrays.copyOf(digest, ELEMENT_DIGEST_LENGTH);
    }

    /**
     * Compute the digest of a module from the digests of all its concrete elements.
     *
     * @param elementDigests digests from {@link #computeElementDigest}, by element path
     * @return module digest (32 bytes)
     * @throws IllegalArgumentException if a path is not well-formed or an element digest does not have 16 bytes
     */
    public static byte[] computeModuleDigest(MapIterable<String, byte[]> elementDigests)
    {
        return PrefixedDigest.compute(MODULE_PREFIX, writer -> elementDigests.keysView().toSortedList().forEach(path ->
        {
            if (TextTools.indexOfUnpairedSurrogate(path) != -1)
            {
                throw new IllegalArgumentException(StringEscape.escape(new StringBuilder("Cannot compute a digest of a module: unpaired surrogate in the path: '"), path).append('\'').toString());
            }
            byte[] elementDigest = elementDigests.get(path);
            if (elementDigest.length != ELEMENT_DIGEST_LENGTH)
            {
                throw new IllegalArgumentException("Cannot compute a digest of a module: the digest of " + path + " has " + elementDigest.length + " bytes, not " + ELEMENT_DIGEST_LENGTH);
            }
            DigestEncoder.encodeString(writer, path);
            writer.writeBytes(elementDigest);
        }));
    }
}
