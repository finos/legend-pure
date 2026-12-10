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

package org.finos.legend.pure.m3.serialization.compiler.strings.v3;

import org.eclipse.collections.api.factory.Lists;
import org.finos.legend.pure.m3.serialization.compiler.strings.AbstractTestStringIndexer;
import org.finos.legend.pure.m3.serialization.compiler.strings.StringIndexerExtension;
import org.junit.Assert;
import org.junit.Test;

public class TestStringIndexerV3 extends AbstractTestStringIndexer
{
    private static final String HEX_DIGITS = "0123456789ABCDEF";

    @Test
    public void testOneQuoteInBracketsBytes()
    {
        // simple bracketed: the quote after '[' or '=' is also the quote before ']'
        assertBytes("00 00 00 03 00 00 00 03 02 01 27 02 01 78 C0 D8 D7 D9", "x[']");
        assertBytes("00 00 00 03 00 00 00 02 02 01 27 C0 D5 D7 D8", "[']");
        assertBytes("00 00 00 03 00 00 00 03 02 01 61 02 03 6B 3D 27 C0 D7 D8 D9", "a[k=']");

        // quoted and keyed: the quotes are different characters
        assertBytes("00 00 00 03 00 00 00 02 02 01 61 C8 D7 D5 D8", "a['']");
        assertBytes("00 00 00 03 00 00 00 03 02 01 61 02 01 6B C4 D7 D8 D5 D9", "a[k='']");
    }

    private void assertBytes(String expected, String... strings)
    {
        byte[] bytes = toBytes(Lists.immutable.with(strings));
        StringBuilder builder = new StringBuilder(bytes.length * 3);
        for (byte b : bytes)
        {
            if (builder.length() > 0)
            {
                builder.append(' ');
            }
            builder.append(HEX_DIGITS.charAt((b >>> 4) & 0xF)).append(HEX_DIGITS.charAt(b & 0xF));
        }
        Assert.assertEquals(String.join(", ", strings), expected, builder.toString());
    }

    @Override
    protected int getExtensionVersion()
    {
        return 3;
    }

    @Override
    protected StringIndexerExtension getExtension()
    {
        return new StringIndexerV3();
    }
}
