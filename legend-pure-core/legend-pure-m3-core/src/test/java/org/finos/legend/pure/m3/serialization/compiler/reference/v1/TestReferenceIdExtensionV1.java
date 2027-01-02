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

package org.finos.legend.pure.m3.serialization.compiler.reference.v1;

import org.finos.legend.pure.m3.serialization.compiler.reference.AbstractReferenceIdExtensionTest;
import org.finos.legend.pure.m3.serialization.compiler.reference.InvalidReferenceIdException;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

public class TestReferenceIdExtensionV1 extends AbstractReferenceIdExtensionTest
{
    @BeforeClass
    public static void setUpExtension()
    {
        extension = new ReferenceIdExtensionV1();
    }

    @Test
    public void testElementPathsOfOtherIds()
    {
        Assert.assertEquals("a::B", this.resolver.getElementPath("a::B.classifierGenericType"));
        Assert.assertEquals("a::B", this.resolver.getElementPath("a::B.properties['c::D.e']"));
        Assert.assertEquals("a::B", this.resolver.getElementPath("a::B.'c::D.e'[2].properties[id='f']"));
        Assert.assertEquals("Root", this.resolver.getElementPath("Root.classifierGenericType"));

        // Not written in ids, but accepted
        Assert.assertEquals("Root", this.resolver.getElementPath("::"));
        Assert.assertEquals("Root", this.resolver.getElementPath("::.classifierGenericType"));
    }

    @Test
    public void testElementPathsOfInvalidIds()
    {
        Assert.assertThrows(InvalidReferenceIdException.class, () -> this.resolver.getElementPath("a::"));
        Assert.assertThrows(InvalidReferenceIdException.class, () -> this.resolver.getElementPath("a::B."));
        Assert.assertThrows(InvalidReferenceIdException.class, () -> this.resolver.getElementPath("a::B.properties['c'"));
        Assert.assertThrows(InvalidReferenceIdException.class, () -> this.resolver.getElementPath("a::B.properties[+1]"));
    }
}
