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

package org.finos.legend.pure.m3.navigation.enumeration;

import org.finos.legend.pure.m3.coreinstance.meta.pure.metamodel.type.Any;
import org.finos.legend.pure.m3.navigation.M3Paths;
import org.finos.legend.pure.m3.navigation.M3Properties;
import org.finos.legend.pure.m3.navigation.ProcessorSupport;
import org.finos.legend.pure.m4.coreinstance.AbstractCoreInstanceWrapper;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;

public class Enumeration
{
    public static boolean isEnumeration(CoreInstance type, ProcessorSupport processorSupport)
    {
        if (type == null)
        {
            return false;
        }
        if (type instanceof org.finos.legend.pure.m3.coreinstance.meta.pure.metamodel.type.Enumeration)
        {
            return true;
        }
        return (!(type instanceof Any) || (type instanceof AbstractCoreInstanceWrapper)) && processorSupport.instance_instanceOf(type, M3Paths.Enumeration);
    }

    public static CoreInstance findEnum(CoreInstance enumeration, String name)
    {
        return enumeration.getValueInValueForMetaPropertyToManyWithKey(M3Properties.values, M3Properties.name, name);
    }
}
