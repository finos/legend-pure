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

import java.math.BigDecimal;

public interface DecimalCoreInstance extends PrimitiveCoreInstance<BigDecimal>
{
    Function<CoreInstance, BigDecimal> FROM_CORE_INSTANCE_FN = instance -> (instance == null) ? null : ((DecimalCoreInstance) instance).getValue();

    @Override
    DecimalCoreInstance copy();

    /**
     * Get the canonical numeral of a Decimal value, which is what names it in the compiled graph. It is read back by
     * {@link BigDecimal#BigDecimal(String)} as exactly the value it names, with the same unscaled value and scale.
     * <p>
     * If the scale is zero or more, this is the plain numeral with as many digits after the point as the scale, such as
     * {@code 1000} or {@code 7.50}. No plain numeral has a negative scale. For that, this is the unscaled value,
     * {@code E}, and the negated scale, such as {@code 1E3} or {@code 15E2}.
     *
     * @param value Decimal value
     * @return canonical numeral
     */
    static String toCanonicalNumeral(BigDecimal value)
    {
        int scale = value.scale();
        return (scale < 0) ? (value.unscaledValue() + "E" + -((long) scale)) : value.toPlainString();
    }
}
