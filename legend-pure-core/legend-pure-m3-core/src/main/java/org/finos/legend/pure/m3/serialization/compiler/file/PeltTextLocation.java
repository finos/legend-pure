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

package org.finos.legend.pure.m3.serialization.compiler.file;

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.MutableList;

/**
 * Where {@link PeltTextReader} or {@link PeltTextWriter} is in the JSON, for error messages. It is shown as a path of
 * keys and array indexes, such as {@code instances[3].properties[0].name}.
 */
class PeltTextLocation
{
    private final MutableList<Object> steps = Lists.mutable.empty();

    void enterKey(String key)
    {
        this.steps.add(key);
    }

    void enterIndex(int index)
    {
        this.steps.add(index);
    }

    void leave()
    {
        this.steps.remove(this.steps.size() - 1);
    }

    /**
     * Append {@code " at "} and the location to an error message, or nothing at the top level.
     *
     * @param builder error message builder
     * @return the same builder
     */
    StringBuilder appendTo(StringBuilder builder)
    {
        this.steps.forEachWithIndex((step, i) ->
        {
            if (i == 0)
            {
                builder.append(" at ");
            }
            if (step instanceof Integer)
            {
                builder.append('[').append(step).append(']');
            }
            else
            {
                builder.append((i == 0) ? "" : ".").append(step);
            }
        });
        return builder;
    }
}
