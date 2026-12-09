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

package org.finos.legend.pure.runtime.java.compiled.metadata;

import org.eclipse.collections.api.list.ListIterable;
import org.finos.legend.pure.m3.exception.PureExecutionException;
import org.finos.legend.pure.m3.execution.ExecutionSupport;
import org.finos.legend.pure.m4.coreinstance.SourceInformation;
import org.finos.legend.pure.m4.exception.PureException;
import org.finos.legend.pure.runtime.java.compiled.generation.processors.support.CompiledSupport;
import org.finos.legend.pure.runtime.java.compiled.generation.processors.support.function.SharedPureFunction;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

public final class JavaMethodWithParamsSharedPureFunction<R> implements SharedPureFunction<R>
{
    private final Method method;
    private final Class<?>[] paramClasses;
    private final int multiplicityBoundCount;
    private final SourceInformation sourceInformation;
    private final boolean appendExecutionSupportParameter;

    public JavaMethodWithParamsSharedPureFunction(Method method, Class<?>[] paramClasses, SourceInformation sourceInformation)
    {
        this(method, paramClasses, 0, sourceInformation);
    }

    /**
     * Wrap a Java method that takes, after the values of a Pure function's parameters, the lower and upper bounds of
     * the function's multiplicity parameters. Error messages list only the values of the Pure function's parameters.
     *
     * @param method                 Java method
     * @param paramClasses           types of the Java method's parameters
     * @param multiplicityBoundCount number of bounds that follow the values of the Pure function's parameters
     * @param sourceInformation      source information of the Pure function
     */
    public JavaMethodWithParamsSharedPureFunction(Method method, Class<?>[] paramClasses, int multiplicityBoundCount, SourceInformation sourceInformation)
    {
        this.method = method;
        this.paramClasses = paramClasses;
        this.multiplicityBoundCount = multiplicityBoundCount;
        this.sourceInformation = sourceInformation;
        this.appendExecutionSupportParameter = (this.paramClasses.length > 0 && (this.paramClasses[paramClasses.length - 1] == ExecutionSupport.class));
    }

    public Class<?>[] getParametersTypes()
    {
        return this.paramClasses;
    }

    @Override
    @SuppressWarnings("unchecked")
    public R execute(ListIterable<?> vars, ExecutionSupport es)
    {
        try
        {
            return (R) this.method.invoke(null, getMethodArgs(vars, es));
        }
        catch (IllegalArgumentException e)
        {
            getPureArguments(vars).forEachWithIndex((var, i) ->
            {
                if (!this.paramClasses[i].isInstance(var))
                {
                    String argumentType = CompiledSupport.getPureClassName(var);
                    String paramType = CompiledSupport.getPureClassName(this.paramClasses[i]);
                    throw new PureExecutionException(this.sourceInformation, "Error during dynamic function evaluation. The type " + argumentType + " is not compatible with the type " + paramType, e);
                }
            });
            throw e;
        }
        catch (IllegalAccessException e)
        {
            throw new PureExecutionException(this.sourceInformation, "Failed to invoke java function.", e);
        }
        catch (Exception e)
        {
            PureException pureException = PureException.findPureException(e);
            if (pureException != null)
            {
                throw pureException;
            }
            ListIterable<?> pureArguments = getPureArguments(vars);
            StringBuilder builder = new StringBuilder("Unexpected error executing function");
            if (pureArguments.notEmpty() && pureArguments.anySatisfy(v -> !(v instanceof ExecutionSupport)))
            {
                pureArguments.asLazy().reject(v -> v instanceof ExecutionSupport).appendString(builder, " with params [", ", ", "]");
            }
            throw new PureExecutionException(this.sourceInformation, builder.toString(), (e instanceof InvocationTargetException) ? e.getCause() : e);
        }
    }

    private ListIterable<?> getPureArguments(ListIterable<?> vars)
    {
        return (this.multiplicityBoundCount == 0) ? vars : vars.subList(0, vars.size() - this.multiplicityBoundCount);
    }

    private Object[] getMethodArgs(ListIterable<?> vars, ExecutionSupport es)
    {
        if (!this.appendExecutionSupportParameter)
        {
            return vars.toArray();
        }

        Object[] result = vars.toArray(new Object[vars.size() + 1]);
        result[result.length - 1] = es;
        return result;
    }
}
