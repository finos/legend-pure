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

package org.finos.legend.pure.m3.serialization.compiler.metadata.v1;

import org.finos.legend.pure.m3.serialization.compiler.metadata.AbstractTestModuleMetadataSerializerExtension;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleManifest;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadata;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataSerializer;
import org.finos.legend.pure.m3.serialization.compiler.metadata.ModuleMetadataSerializerExtension;
import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

public class TestModuleMetadataSerializerV1 extends AbstractTestModuleMetadataSerializerExtension
{
    private static final String HEX_DIGITS = "0123456789ABCDEF";

    private final ModuleMetadataSerializer serializer = ModuleMetadataSerializer.builder().withExtension(getExtension()).build();

    @Override
    @Test
    public void testSimpleModuleWithDependencies()
    {
        // version 1 predates dependencies, so it rejects a manifest that has them, rather than dropping them
        ModuleMetadata metadata = getSimpleModuleWithDependencies();
        IllegalArgumentException e = Assert.assertThrows(IllegalArgumentException.class, () -> this.serializer.serializeManifest(new ByteArrayOutputStream(), metadata.getManifest()));
        Assert.assertEquals("Module dependent_module has dependencies (other_module, platform), which module metadata version 1 cannot hold", e.getMessage());

        // without them, the module serializes as any other
        testModuleMetadataSerializes(ModuleMetadata.builder(metadata).withNoDependencies().build());
    }

    @Test
    public void testManifestWrittenBeforeDependencies()
    {
        // the manifest of getSimpleModuleWithOneSource, as legend-pure 5.63.0, which predates dependencies, wrote it
        String hex = "2F 39 EC 36 29 C7 26 AD 00 00 00 01 00 00 00 03 " +
                "00 00 00 09 02 05 6D 6F 64 65 6C 02 07 63 6C 61 " +
                "73 73 65 73 02 0C 4D 79 4F 74 68 65 72 43 6C 61 " +
                "73 73 22 02 D8 A6 02 0D 4D 79 53 69 6D 70 6C 65 " +
                "43 6C 61 73 73 02 0D 73 69 6D 70 6C 65 5F 6D 6F " +
                "64 75 6C 65 42 03 D7 D8 D9 42 03 D7 D8 DB 82 03 " +
                "DC D7 DA DC 00 00 00 02 DD C3 DF 00 06 01 06 01 " +
                "0A 01 DE C3 DF 00 01 01 01 01 05 01";
        ModuleManifest expected = getSimpleModuleWithOneSource().getManifest();
        Assert.assertEquals(expected, this.serializer.deserializeManifest(new ByteArrayInputStream(fromHex(hex))));

        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        this.serializer.serializeManifest(stream, expected);
        Assert.assertEquals(hex, toHex(stream.toByteArray()));
    }

    @Override
    protected ModuleMetadataSerializerExtension getExtension()
    {
        return new ModuleMetadataSerializerV1();
    }

    private static byte[] fromHex(String hex)
    {
        String[] digits = hex.split(" ");
        byte[] bytes = new byte[digits.length];
        for (int i = 0; i < digits.length; i++)
        {
            bytes[i] = (byte) Integer.parseInt(digits[i], 16);
        }
        return bytes;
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
}
