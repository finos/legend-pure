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

package org.finos.legend.pure.m4.coreinstance.primitive;

import org.eclipse.collections.api.block.function.Function;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.finos.legend.pure.m4.tools.NumberTools;

import java.math.BigDecimal;

public interface FloatCoreInstance extends PrimitiveCoreInstance<BigDecimal>
{
    Function<CoreInstance, BigDecimal> FROM_CORE_INSTANCE_FN = instance -> (instance == null) ? null : ((FloatCoreInstance) instance).getValue();

    @Override
    FloatCoreInstance copy();

    /**
     * Get the canonical value of a Pure Float.
     *
     * @param value Pure Float value
     * @return canonical value
     * @deprecated Use {@link NumberTools#canonicalizePureFloat} instead. Retained for backward compatibility.
     */
    @Deprecated
    static BigDecimal canonicalizeBigDecimal(BigDecimal value)
    {
        return NumberTools.canonicalizePureFloat(value);
    }
}
