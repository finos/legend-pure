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

package org.finos.legend.pure.m3.serialization.compiler.file.v1;

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.ListIterable;
import org.finos.legend.pure.m3.serialization.compiler.file.AbstractFilePathProviderExtensionTest;
import org.finos.legend.pure.m3.serialization.compiler.file.FilePathProviderExtension;
import org.junit.Assert;
import org.junit.Test;

public class TestFilePathProviderExtensionV1 extends AbstractFilePathProviderExtensionTest
{
    private static final String ALPHABET = "abcdefghijklmnopqrstuvwxyz";
    private static final String MODULE_DIR = "org/finos/legend/pure/module/";

    @Override
    protected ListIterable<String> getExpectedElementPrefixDirs()
    {
        return null;
    }

    @Override
    protected String getExpectedElementFilenameExtension()
    {
        return ".pelt";
    }

    @Override
    protected ListIterable<String> getExpectedModuleMetadataPrefixDirs()
    {
        return Lists.immutable.with("org", "finos", "legend", "pure", "module");
    }

    @Override
    protected String getExpectedModuleManifestFilenameExtension()
    {
        return ".pmf";
    }

    @Override
    protected String getExpectedModuleSourceMetadataFilenameExtension()
    {
        return ".psr";
    }

    @Override
    protected String getExpectedModuleExternalReferenceMetadataFilenameExtension()
    {
        return ".pxr";
    }

    @Override
    protected String getExpectedModuleElementBackReferenceMetadataFilenameExtension()
    {
        return ".pbr";
    }

    @Override
    protected FilePathProviderExtension getExtension()
    {
        return new FilePathProviderExtensionV1();
    }

    @Test
    public void testSpread()
    {
        // The values of SpreadFunctions.longSpreadOne from Eclipse Collections, which these must never leave
        Assert.assertEquals(0L, FilePathProviderExtensionV1.spread(0L));
        Assert.assertEquals(-6207034872000086867L, FilePathProviderExtensionV1.spread(1L));
        Assert.assertEquals(-2348236215798108820L, FilePathProviderExtensionV1.spread(97L));
        Assert.assertEquals(3676447141540246383L, FilePathProviderExtensionV1.spread(-1L));
        Assert.assertEquals(-6685881284164370951L, FilePathProviderExtensionV1.spread(Long.MIN_VALUE));
        Assert.assertEquals(-3917864585336750372L, FilePathProviderExtensionV1.spread(Long.MAX_VALUE));
        Assert.assertEquals(8454180168914620052L, FilePathProviderExtensionV1.spread(0x0123456789ABCDEFL));
    }

    @Test
    public void testHashOverage()
    {
        assertHashOverage(0L, "0000000000000", "");
        assertHashOverage(97L, "0000000000031", "a");
        assertHashOverage(-2348236215798108722L, "duqb3j9maaree", "ab");
        assertHashOverage(6950668482129537676L, "60tds522dbakc", "abc");
        assertHashOverage(-895522193269313661L, "f74jn9tar8bs3", "Avestan");
        assertHashOverage(-5733343490630880054L, "b0roif34qbt6a", "longSpreadOne");

        // A supplementary character counts once, as its code point
        assertHashOverage(66560L, "0000000002100", "𐐀");
        assertHashOverage(-224887085502548763L, "fpo8acch0od75", "a𐐀b");

        // Only the given range counts
        Assert.assertEquals(6950668482129537676L, FilePathProviderExtensionV1.hashOverage("xyabcxy", 2, 5));
    }

    @Test
    public void testLongElementNames()
    {
        // For the element pkg::<name>, where <name> repeats the alphabet up to the given length: a file name of more
        // than 126 characters keeps its first characters, then the hash of the rest, padded to 13 characters, then the
        // extension
        assertElementFilePaths(121, "pkg/" + alphabet(121) + ".pelt", MODULE_DIR + "m/pkg/" + alphabet(121) + ".pbr");
        assertElementFilePaths(122, "pkg/" + alphabet(108) + "52tisufrbfm28.pelt", MODULE_DIR + "m/pkg/" + alphabet(122) + ".pbr");
        assertElementFilePaths(123, "pkg/" + alphabet(108) + "bnno9dd9bvkme.pelt", MODULE_DIR + "m/pkg/" + alphabet(109) + "c323rv9kr7tfk.pbr");
        assertElementFilePaths(128, "pkg/" + alphabet(108) + "0rq0a52sf28du.pelt", MODULE_DIR + "m/pkg/" + alphabet(109) + "019utp3t3pc72.pbr");
        assertElementFilePaths(130, "pkg/" + alphabet(108) + "74d13ahrei85t.pelt", MODULE_DIR + "m/pkg/" + alphabet(109) + "4hr3v6q47lgr1.pbr");
    }

    @Test
    public void testLongModuleNames()
    {
        // A module name of 131 characters, as a metadata file name and as a directory
        StringBuilder builder = new StringBuilder("module");
        while (builder.length() < 131)
        {
            builder.append("_part");
        }
        String moduleName = builder.toString();
        Assert.assertEquals(MODULE_DIR + moduleName.substring(0, 109) + "6mbtqhhmus8d1.pmf", this.extension.getModuleManifestFilePath(moduleName, "/"));
        Assert.assertEquals(MODULE_DIR + moduleName.substring(0, 109) + "6mbtqhhmus8d1.pbr", this.extension.getModuleBackReferenceIndexFilePath(moduleName, "/"));
        Assert.assertEquals(MODULE_DIR + moduleName.substring(0, 113) + "1hf41p366kekv/pkg/Short.pbr", this.extension.getModuleElementBackReferenceMetadataFilePath(moduleName, "pkg::Short", "/"));
    }

    private void assertElementFilePaths(int nameLength, String expectedElementFilePath, String expectedBackReferenceFilePath)
    {
        String elementPath = "pkg::" + alphabet(nameLength);
        Assert.assertEquals(elementPath, expectedElementFilePath, this.extension.getElementFilePath(elementPath, "/"));
        Assert.assertEquals(elementPath, expectedBackReferenceFilePath, this.extension.getModuleElementBackReferenceMetadataFilePath("m", elementPath, "/"));
    }

    private static void assertHashOverage(long expectedHash, String expectedSuffix, String string)
    {
        long hash = FilePathProviderExtensionV1.hashOverage(string, 0, string.length());
        Assert.assertEquals(string, expectedHash, hash);
        String base32 = Long.toUnsignedString(hash, 32);
        Assert.assertEquals(string, expectedSuffix, "0000000000000".substring(base32.length()) + base32);
    }

    private static String alphabet(int length)
    {
        StringBuilder builder = new StringBuilder(length);
        while (builder.length() < length)
        {
            builder.append(ALPHABET.charAt(builder.length() % ALPHABET.length()));
        }
        return builder.toString();
    }
}
