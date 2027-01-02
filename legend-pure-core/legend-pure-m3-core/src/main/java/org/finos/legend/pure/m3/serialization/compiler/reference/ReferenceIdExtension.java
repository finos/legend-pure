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

package org.finos.legend.pure.m3.serialization.compiler.reference;

import org.finos.legend.pure.m3.navigation.ProcessorSupport;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;

import java.util.function.Function;

/**
 * A version of reference ids. Versions can differ in the syntax of their ids and in how the ids lead to instances, but
 * two rules hold in every version:
 * <ul>
 *   <li>The id of a packageable element is its path.</li>
 *   <li>An id shows which element its instance belongs to: see {@link ReferenceIdResolver#getElementPath}.</li>
 * </ul>
 * Nothing else is common to all versions. In particular, a version need not reject the ids of another, and the same
 * string can be an id of different instances in two versions. So an id must be resolved with the version that it was
 * provided by, and the ids of different versions must not be compared, except those of packageable elements.
 */
public interface ReferenceIdExtension
{
    int version();

    ReferenceIdProvider newProvider(ProcessorSupport processorSupport);

    ReferenceIdResolver newResolver(Function<? super String, ? extends CoreInstance> packagePathResolver);
}
