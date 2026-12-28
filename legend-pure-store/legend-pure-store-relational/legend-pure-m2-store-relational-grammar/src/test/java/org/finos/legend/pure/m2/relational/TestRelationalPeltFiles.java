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

package org.finos.legend.pure.m2.relational;

import org.finos.legend.pure.m3.serialization.compiler.file.PeltFileChecker;
import org.finos.legend.pure.m3.serialization.runtime.PureRuntime;
import org.finos.legend.pure.m3.serialization.runtime.PureRuntimeBuilder;
import org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiled;
import org.junit.BeforeClass;
import org.junit.Test;

public class TestRelationalPeltFiles extends AbstractPureTestWithCoreCompiled
{
    @BeforeClass
    public static void setUpRuntime()
    {
        // compile every module from source, rather than loading any from the cache
        setUpRuntime(getFunctionExecution(), getCodeStorage(), getFactoryRegistryOverride(), getOptions(), getExtra(), false);
    }

    @Test
    public void testFileRoundTrips()
    {
        PeltFileChecker.checkRoundTrips(runtime, "platform", "platform_dsl_mapping", "platform_dsl_store", "platform_store_relational");
    }

    @Test
    public void testFilesFromAnotherCompilation()
    {
        PureRuntime otherRuntime = new PureRuntimeBuilder(getCodeStorage()).buildAndInitialize();
        PeltFileChecker.checkSameFiles(runtime, otherRuntime);
    }
}
