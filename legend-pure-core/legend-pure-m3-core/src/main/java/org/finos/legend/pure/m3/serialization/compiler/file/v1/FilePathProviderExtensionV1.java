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
import org.eclipse.collections.api.list.ImmutableList;
import org.finos.legend.pure.m3.navigation.M3Paths;
import org.finos.legend.pure.m3.navigation.PackageableElement.PackageableElement;
import org.finos.legend.pure.m3.serialization.compiler.file.FilePathProviderExtension;
import org.finos.legend.pure.m3.tools.FilePathFormatter;

public class FilePathProviderExtensionV1 implements FilePathProviderExtension
{
    private static final String ELEMENT_FILE_EXTENSION = ".pelt";

    private static final ImmutableList<String> MODULE_FILE_DIR = Lists.immutable.with("org", "finos", "legend", "pure", "module");
    private static final String MODULE_MANIFEST_FILE_EXTENSION = ".pmf";
    private static final String MODULE_SOURCE_METADATA_FILE_EXTENSION = ".psr";
    private static final String MODULE_EXT_REF_FILE_EXTENSION = ".pxr";
    private static final String MODULE_ELEMENT_BACK_REF_FILE_EXTENSION = ".pbr";
    private static final String MODULE_FUNCTION_NAME_FILE_EXTENSION = ".pfn";

    // This version's file names: each takes at most 126 UTF-16 code units, extension included, and a longer one is
    // cut and ends with the hash of the part cut off, in 13 base-32 digits. These settings, the hash function, and
    // FilePathFormatter's fixed rules make this version's file names, so none may change: readers find files by
    // computing their names.
    private static final FilePathFormatter FILE_PATH_FORMATTER = new FilePathFormatter(126, FilePathFormatter.LengthUnit.UTF16_CODE_UNITS, 32, FilePathProviderExtensionV1::hashOverage);

    @Override
    public int version()
    {
        return 1;
    }

    @Override
    public String getElementFilePath(String elementPath, String fsSeparator)
    {
        return PackageableElement.DEFAULT_PATH_SEPARATOR.equals(elementPath) ?
               (M3Paths.Root + ELEMENT_FILE_EXTENSION) :
               FILE_PATH_FORMATTER.toFilePath(elementPath, PackageableElement.DEFAULT_PATH_SEPARATOR, fsSeparator, ELEMENT_FILE_EXTENSION);
    }

    @Override
    public String getModuleManifestFilePath(String moduleName, String fsSeparator)
    {
        return getModuleMetadataFilePath(moduleName, fsSeparator, MODULE_MANIFEST_FILE_EXTENSION);
    }

    @Override
    public String getModuleSourceMetadataFilePath(String moduleName, String fsSeparator)
    {
        return getModuleMetadataFilePath(moduleName, fsSeparator, MODULE_SOURCE_METADATA_FILE_EXTENSION);
    }

    @Override
    public String getModuleExternalReferenceMetadataFilePath(String moduleName, String fsSeparator)
    {
        return getModuleMetadataFilePath(moduleName, fsSeparator, MODULE_EXT_REF_FILE_EXTENSION);
    }

    @Override
    public String getModuleElementBackReferenceMetadataFilePath(String moduleName, String elementPath, String fsSeparator)
    {
        StringBuilder builder = new StringBuilder(moduleName.length() + elementPath.length() + MODULE_ELEMENT_BACK_REF_FILE_EXTENSION.length() + (MODULE_FILE_DIR.size() * fsSeparator.length()) + 24);
        FILE_PATH_FORMATTER.appendFilePathName(appendModuleFileDir(builder, fsSeparator), moduleName).append(fsSeparator);
        return FILE_PATH_FORMATTER.toFilePath(builder, PackageableElement.DEFAULT_PATH_SEPARATOR.equals(elementPath) ? M3Paths.Root : elementPath, PackageableElement.DEFAULT_PATH_SEPARATOR, fsSeparator, MODULE_ELEMENT_BACK_REF_FILE_EXTENSION).toString();
    }

    @Override
    public String getModuleBackReferenceIndexFilePath(String moduleName, String fsSeparator)
    {
        return getModuleMetadataFilePath(moduleName, fsSeparator, MODULE_ELEMENT_BACK_REF_FILE_EXTENSION);
    }

    @Override
    public String getModuleFunctionNameMetadataFilePath(String moduleName, String fsSeparator)
    {
        return getModuleMetadataFilePath(moduleName, fsSeparator, MODULE_FUNCTION_NAME_FILE_EXTENSION);
    }

    private String getModuleMetadataFilePath(String moduleName, String fsSeparator, String extension)
    {
        StringBuilder builder = new StringBuilder(moduleName.length() + extension.length() + (MODULE_FILE_DIR.size() * fsSeparator.length()) + 24);
        return FILE_PATH_FORMATTER.appendFilePathName(appendModuleFileDir(builder, fsSeparator), moduleName, extension).toString();
    }

    private StringBuilder appendModuleFileDir(StringBuilder builder, String fsSeparator)
    {
        MODULE_FILE_DIR.forEach(name -> builder.append(name).append(fsSeparator));
        return builder;
    }

    /**
     * The hash of the overage of a name that is too long to be a file name, which the file name ends with. Starting
     * from 0, for each code point of the overage in turn, the hash becomes {@link #spread} of the hash so far, plus the
     * code point, modulo 2^64. It is part of this version's file names, so it must never change: readers find files by
     * computing their names.
     */
    static long hashOverage(String string, int start, int end)
    {
        long hash = 0;
        for (int i = start, cp; i < end; i += Character.charCount(cp))
        {
            hash = spread(hash) + (cp = string.codePointAt(i));
        }
        return hash;
    }

    /**
     * Spread the bits of a 64-bit value: three xor-shifts and two multiplications. This is
     * {@code SpreadFunctions.longSpreadOne} from Eclipse Collections (copyright 2015 Goldman Sachs; EPL-1.0 and
     * EDL-1.0), which this class used until it took a copy, so that its file names do not depend on the version of
     * Eclipse Collections.
     */
    static long spread(long value)
    {
        long x = value;
        x ^= x >>> 28;
        x *= 0xC4F419D59D1885A9L;
        x ^= x >>> 43;
        x *= 0xF3649B01E44CF6C3L;
        x ^= x >>> 23;
        return x;
    }
}
