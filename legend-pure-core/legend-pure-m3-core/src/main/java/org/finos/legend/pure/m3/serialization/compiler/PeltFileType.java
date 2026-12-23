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

/**
 * The types of PELT files. Every PELT file starts with the signature of its type, a 64-bit integer. It is the value of a
 * short name, such as {@code PureElement}, read as a base 36 number. After it comes the version of the serializer
 * extension that wrote the file, a 32-bit integer. Both are big-endian.
 */
public enum PeltFileType
{
    ELEMENT("PureElement"),
    MODULE_MANIFEST("PureManifest"),
    MODULE_SOURCE_METADATA("PureSource"),
    MODULE_EXTERNAL_REFERENCE_METADATA("PureExtRefs"),
    ELEMENT_BACK_REFERENCE_METADATA("PureBackRefs"),
    MODULE_BACK_REFERENCE_INDEX("PureBRIndex"),
    MODULE_FUNCTION_NAME_METADATA("PureFuncName");

    private final long signature;

    PeltFileType(String signatureName)
    {
        this.signature = Long.parseLong(signatureName, 36);
    }

    /**
     * Get the signature with which files of this type start.
     *
     * @return file signature
     */
    public long getSignature()
    {
        return this.signature;
    }

    /**
     * Get the type of file that starts with the given signature, or null if there is none.
     *
     * @param signature file signature
     * @return file type or null
     */
    public static PeltFileType fromSignature(long signature)
    {
        for (PeltFileType type : values())
        {
            if (type.signature == signature)
            {
                return type;
            }
        }
        return null;
    }
}
