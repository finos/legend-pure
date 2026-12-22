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

package org.finos.legend.pure.runtime.java.interpreted.natives.essentials.string.toString;

import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.api.map.MutableMap;
import org.eclipse.collections.api.stack.MutableStack;
import org.finos.legend.pure.m3.compiler.Context;
import org.finos.legend.pure.m3.navigation.Instance;
import org.finos.legend.pure.m3.navigation.M3Paths;
import org.finos.legend.pure.m3.navigation.M3Properties;
import org.finos.legend.pure.m3.navigation.PrimitiveUtilities;
import org.finos.legend.pure.m3.navigation.ProcessorSupport;
import org.finos.legend.pure.m3.navigation.ValueSpecificationBootstrap;
import org.finos.legend.pure.m3.navigation._class._Class;
import org.finos.legend.pure.m3.navigation.type.Type;
import org.finos.legend.pure.m4.ModelRepository;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.finos.legend.pure.runtime.java.interpreted.ExecutionSupport;
import org.finos.legend.pure.runtime.java.interpreted.FunctionExecutionInterpreted;
import org.finos.legend.pure.runtime.java.interpreted.VariableContext;
import org.finos.legend.pure.runtime.java.interpreted.natives.InstantiationContext;
import org.finos.legend.pure.runtime.java.interpreted.natives.NativeFunction;
import org.finos.legend.pure.runtime.java.interpreted.natives.NumericUtilities;
import org.finos.legend.pure.runtime.java.interpreted.profiler.Profiler;

import java.util.Stack;

public class ToString extends NativeFunction
{
    private final ModelRepository repository;
    private final FunctionExecutionInterpreted functionExecution;

    public ToString(ModelRepository repository, FunctionExecutionInterpreted functionExecution)
    {
        this.repository = repository;
        this.functionExecution = functionExecution;
    }

    @Override
    public CoreInstance execute(ListIterable<? extends CoreInstance> params, Stack<MutableMap<String, CoreInstance>> resolvedTypeParameters, Stack<MutableMap<String, CoreInstance>> resolvedMultiplicityParameters, VariableContext variableContext, MutableStack<CoreInstance> functionExpressionCallStack, Profiler profiler, InstantiationContext instantiationContext, ExecutionSupport executionSupport, Context context, ProcessorSupport processorSupport)
    {
        CoreInstance value = Instance.getValueForMetaPropertyToOneResolved(params.get(0), M3Properties.values, processorSupport);
        CoreInstance type = processorSupport.getClassifier(value);
        if (Type.isPrimitiveType(type, processorSupport))
        {
            String string = M3Paths.Byte.equals(type.getName()) ? PrimitiveUtilities.byteToHexString(PrimitiveUtilities.getByteValue(value)) : NumericUtilities.getPlainName(value);
            return ValueSpecificationBootstrap.newStringLiteral(this.repository, string, processorSupport);
        }
        else
        {
            CoreInstance toStringFunc = findBestToStringFunction(type, processorSupport);
            if (toStringFunc == null)
            {
                return ValueSpecificationBootstrap.newStringLiteral(this.repository, value.getName(), processorSupport);
            }
            else
            {
                return this.functionExecution.executeLambdaFromNative(toStringFunc, params, resolvedTypeParameters, resolvedMultiplicityParameters, getParentOrEmptyVariableContext(variableContext), functionExpressionCallStack, profiler, instantiationContext, executionSupport);
            }
        }
    }

    /**
     * Find the best toString function for the given type.  This checks
     * for toString functions not only for the type itself, but also
     * for generalizations.  Returns the most specific toString function.
     * If there is more than one most specific function, then an arbitrary
     * one is returned.  If no relevant toString function can be found,
     * null is returned.
     *
     * @param type type
     * @return best toString function
     */
    public static CoreInstance findBestToStringFunction(CoreInstance type, ProcessorSupport processorSupport)
    {
        return _Class.findQualifiedPropertyWithNoExplicitArgsUsingGeneralization(type, "toString", processorSupport);
    }
}
