// Copyright 2020 Goldman Sachs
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

package org.finos.legend.pure.m3.tests.imports;

import org.eclipse.collections.api.block.predicate.Predicate2;
import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.impl.test.Verify;
import org.finos.legend.pure.m3.navigation.M3Properties;
import org.finos.legend.pure.m3.navigation.imports.Imports;
import org.finos.legend.pure.m3.serialization.runtime.Source;
import org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiledPlatform;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.junit.After;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.Collection;

public class TestImports extends AbstractPureTestWithCoreCompiledPlatform
{
    @BeforeClass
    public static void setUp()
    {
        setUpRuntime(getExtra());
    }

    @After
    public void cleanRuntime()
    {
        runtime.delete("/platform/pure/graph.pure");
    }

    @Test
    public void testGetImportGroupsForSource()
    {
        String sourceId = "/platform/pure/anonymousCollections.pure";
        Source source = runtime.getSourceById(sourceId);
        Assert.assertNotNull("Could not find source: " + sourceId, source);

        ListIterable<? extends CoreInstance> selectedImportGroups = Imports.getImportGroupsForSource(sourceId, processorSupport);
        Verify.assertSize(1, selectedImportGroups);
        Assert.assertEquals(Source.importForSourceName(sourceId, 1), selectedImportGroups.get(0).getName());
    }

    @Test
    public void testIsImportGroupForSource()
    {
        String sourceId = "/platform/pure/anonymousCollections.pure";
        Source source = runtime.getSourceById(sourceId);
        Assert.assertNotNull("Could not find source: " + sourceId, source);

        Predicate2<CoreInstance, String> isImportGroupForSourcePredicate = new Predicate2<CoreInstance, String>()
        {
            @Override
            public boolean accept(CoreInstance importGroup, String sourceId)
            {
                return Imports.isImportGroupForSource(importGroup, sourceId);
            }
        };

        CoreInstance imports = processorSupport.package_getByUserPath("system::imports");
        ListIterable<? extends CoreInstance> importGroups = imports.getValueForMetaPropertyToMany(M3Properties.children);

        ListIterable<? extends CoreInstance> selectedImportGroups = importGroups.selectWith(isImportGroupForSourcePredicate, sourceId);
        Verify.assertSize(1, selectedImportGroups);
        Assert.assertEquals(Source.importForSourceName(sourceId, 1), selectedImportGroups.get(0).getName());

        ListIterable<? extends CoreInstance> rejectedImportGroups = importGroups.rejectWith(isImportGroupForSourcePredicate, sourceId);
        Verify.assertNotEmpty(rejectedImportGroups);
        Verify.assertContains("coreImport", (Collection<String>) rejectedImportGroups.collect(CoreInstance::getName));
    }

    @Test
    public void testGetImportGroupBaseName()
    {
        String sourceId = "/platform/pure/anonymousCollections.pure";
        Source source = runtime.getSourceById(sourceId);
        Assert.assertNotNull("Could not find source: " + sourceId, source);

        String importGroupName = Source.importForSourceName(sourceId, 1);
        CoreInstance imports = processorSupport.package_getByUserPath("system::imports");
        CoreInstance importGroup = imports.getValueInValueForMetaPropertyToMany(M3Properties.children, importGroupName);
        Assert.assertNotNull("Could not find import group: " + importGroupName, importGroup);

        Assert.assertEquals(Source.formatForImportGroupId(sourceId), Imports.getImportGroupBaseName(importGroup));
    }

    @Test
    public void testGetImportGroupByPathWhenSourceChanges()
    {
        String sourceId = "importGroupByPath.pure";
        String importGroupPath = "system::imports::" + Source.importForSourceName(sourceId, 1);
        String classDefinition = "\nClass test::imports::ImportGroupByPath\n{\n}\n";

        compileTestSource(sourceId, "import test::a::*;\n" + classDefinition);
        CoreInstance importGroup = runtime.getCoreInstance(importGroupPath);
        assertImportGroup(importGroup, "test::a");

        // the imports are the same, so the import group is kept
        runtime.modify(sourceId, "// comment\nimport test::a::*;\n" + classDefinition);
        runtime.compile();
        Assert.assertSame(importGroup, runtime.getCoreInstance(importGroupPath));
        assertImportGroup(importGroup, "test::a");

        // the imports are different, so there is a new import group
        runtime.modify(sourceId, "import test::b::*;\n" + classDefinition);
        runtime.compile();
        assertImportGroup(runtime.getCoreInstance(importGroupPath), "test::b");

        runtime.delete(sourceId);
        runtime.compile();
        Assert.assertNull(runtime.getCoreInstance(importGroupPath));

        compileTestSource(sourceId, "import test::c::*;\n" + classDefinition);
        assertImportGroup(runtime.getCoreInstance(importGroupPath), "test::c");

        runtime.delete(sourceId);
        runtime.compile();
        Assert.assertNull(runtime.getCoreInstance(importGroupPath));
    }

    private void assertImportGroup(CoreInstance importGroup, String expectedImport)
    {
        CoreInstance _import = importGroup.getValueForMetaPropertyToOne(M3Properties.imports);
        Assert.assertEquals(expectedImport, _import.getValueForMetaPropertyToOne(M3Properties.path).getName());

        CoreInstance imports = processorSupport.package_getByUserPath("system::imports");
        Assert.assertSame(imports.getValueInValueForMetaPropertyToMany(M3Properties.children, importGroup.getName()), importGroup);
    }
}
