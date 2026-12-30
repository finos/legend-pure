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

import org.finos.legend.pure.m3.navigation.M3Paths;
import org.finos.legend.pure.m3.navigation.PackageableElement.PackageableElement;
import org.finos.legend.pure.m3.navigation.graph.GraphPath;
import org.finos.legend.pure.m3.serialization.compiler.reference.AbstractReferenceIdResolver;
import org.finos.legend.pure.m3.serialization.compiler.reference.InvalidReferenceIdException;
import org.finos.legend.pure.m3.serialization.compiler.reference.UnresolvableReferenceIdException;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Function;

class ReferenceIdResolverV1 extends AbstractReferenceIdResolver
{
    private static final Logger LOGGER = LoggerFactory.getLogger(ReferenceIdResolverV1.class);

    ReferenceIdResolverV1(Function<? super String, ? extends CoreInstance> packagePathResolver)
    {
        super(packagePathResolver);
    }

    @Override
    public int version()
    {
        return 1;
    }

    @Override
    public CoreInstance resolveReference(String referenceId)
    {
        boolean debug = LOGGER.isDebugEnabled();
        long start = debug ? System.nanoTime() : 0L;
        GraphPath graphPath = parse(referenceId);
        try
        {
            CoreInstance result = graphPath.resolve(this.packagePathResolver);
            if (debug)
            {
                long end = System.nanoTime();
                LOGGER.debug("Resolved {} in {}s", referenceId, (end - start) / 1_000_000_000.0);
            }
            return result;
        }
        catch (Exception e)
        {
            throw new UnresolvableReferenceIdException(referenceId, e);
        }
    }

    @Override
    public String getElementPath(String referenceId)
    {
        String path = parse(referenceId).getStartNodePath();
        // A graph path can also start from the root package as ::, though no id is written that way
        return PackageableElement.DEFAULT_PATH_SEPARATOR.equals(path) ? M3Paths.Root : path;
    }

    private static GraphPath parse(String referenceId)
    {
        if (referenceId == null)
        {
            throw new InvalidReferenceIdException(null);
        }
        try
        {
            return GraphPath.parse(referenceId);
        }
        catch (Exception e)
        {
            throw new InvalidReferenceIdException(referenceId, e);
        }
    }
}
