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

package org.finos.legend.pure.runtime.java.compiled.generation.processors.support;

import org.eclipse.collections.api.LazyIterable;
import org.eclipse.collections.api.RichIterable;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.api.map.MutableMap;
import org.eclipse.collections.impl.utility.Iterate;
import org.finos.legend.pure.m3.coreinstance.meta.pure.metamodel.multiplicity.Multiplicity;
import org.finos.legend.pure.m3.coreinstance.meta.pure.metamodel.multiplicity.MultiplicityValue;
import org.finos.legend.pure.m3.coreinstance.meta.pure.metamodel.type.Any;
import org.finos.legend.pure.m3.coreinstance.meta.pure.metamodel.type.FunctionType;
import org.finos.legend.pure.m3.coreinstance.meta.pure.metamodel.type.Type;
import org.finos.legend.pure.m3.coreinstance.meta.pure.metamodel.type.generics.GenericType;
import org.finos.legend.pure.m3.coreinstance.meta.pure.metamodel.valuespecification.InstanceValue;
import org.finos.legend.pure.m3.coreinstance.meta.pure.metamodel.valuespecification.VariableExpression;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;

/**
 * Binds the multiplicity parameters of a function that is called as a value, by eval or evaluate, from the values it
 * is called with. This follows the interpreter. First, the type of each value binds the multiplicity parameters in
 * the type of its parameter: a function given for a parameter of type {@code Function<{->X[o]}>} binds {@code o} to
 * the return multiplicity of the function's own type. Then the number of values given for a parameter whose
 * multiplicity is a parameter binds that parameter. A later binding replaces an earlier one.
 */
public final class MultiplicityParameterBindings
{
    private MultiplicityParameterBindings()
    {
    }

    /**
     * Bind the multiplicity parameters of a function type from the values that a function of that type is called
     * with. The value for each parameter is a collection, a single value, or null for no values.
     *
     * @param functionType function type
     * @param arguments    values for the parameters of the function type
     * @return the lower and upper bound of each multiplicity parameter of the function type, in order, with -1 for no
     * upper bound and [0..*] for a parameter that could not be bound; or null if no parameter could be bound
     */
    public static int[] bindFromArguments(FunctionType functionType, Object[] arguments)
    {
        RichIterable<? extends InstanceValue> multiplicityParameters = functionType._multiplicityParameters();
        if (multiplicityParameters.isEmpty() || (arguments == null))
        {
            return null;
        }

        // A null binding leaves the parameter unbound, and replaces an earlier binding as it does in the interpreter
        MutableMap<String, int[]> bindings = Maps.mutable.empty();
        ListIterable<? extends VariableExpression> parameters = functionType._parameters().toList();
        int count = Math.min(parameters.size(), arguments.length);
        for (int i = 0; i < count; i++)
        {
            GenericType parameterType = parameters.get(i)._genericType();
            if ((parameterType != null) && (parameterType._typeArguments().notEmpty() || parameterType._multiplicityArguments().notEmpty()))
            {
                bindFromType(parameterType, getGenericType(arguments[i]), bindings);
            }
        }
        for (int i = 0; i < count; i++)
        {
            String parameter = parameters.get(i)._multiplicity()._multiplicityParameter();
            if (parameter != null)
            {
                bindings.put(parameter, getSizeBounds(arguments[i]));
            }
        }

        int[] result = new int[2 * multiplicityParameters.size()];
        boolean anyBound = false;
        int index = 0;
        for (InstanceValue multiplicityParameter : multiplicityParameters)
        {
            int[] bounds = bindings.get(getParameterName(multiplicityParameter));
            if (bounds == null)
            {
                result[index++] = 0;
                result[index++] = -1;
            }
            else
            {
                result[index++] = bounds[0];
                result[index++] = bounds[1];
                anyBound = true;
            }
        }
        return anyBound ? result : null;
    }

    private static void bindFromType(GenericType template, GenericType actual, MutableMap<String, int[]> bindings)
    {
        if ((template == null) || (actual == null))
        {
            return;
        }

        FunctionType templateFunctionType = getFunctionType(template);
        FunctionType actualFunctionType = getFunctionType(actual);
        if ((templateFunctionType != null) && (actualFunctionType != null))
        {
            bindFromType(templateFunctionType._returnType(), actualFunctionType._returnType(), bindings);
            bindFromMultiplicity(templateFunctionType._returnMultiplicity(), actualFunctionType._returnMultiplicity(), bindings);
            ListIterable<? extends VariableExpression> templateParameters = templateFunctionType._parameters().toList();
            ListIterable<? extends VariableExpression> actualParameters = actualFunctionType._parameters().toList();
            for (int i = 0, count = Math.min(templateParameters.size(), actualParameters.size()); i < count; i++)
            {
                bindFromType(templateParameters.get(i)._genericType(), actualParameters.get(i)._genericType(), bindings);
                bindFromMultiplicity(templateParameters.get(i)._multiplicity(), actualParameters.get(i)._multiplicity(), bindings);
            }
        }

        ListIterable<? extends GenericType> templateTypeArguments = template._typeArguments().toList();
        ListIterable<? extends GenericType> actualTypeArguments = actual._typeArguments().toList();
        for (int i = 0, count = Math.min(templateTypeArguments.size(), actualTypeArguments.size()); i < count; i++)
        {
            bindFromType(templateTypeArguments.get(i), actualTypeArguments.get(i), bindings);
        }
        ListIterable<? extends Multiplicity> templateMultiplicityArguments = template._multiplicityArguments().toList();
        ListIterable<? extends Multiplicity> actualMultiplicityArguments = actual._multiplicityArguments().toList();
        for (int i = 0, count = Math.min(templateMultiplicityArguments.size(), actualMultiplicityArguments.size()); i < count; i++)
        {
            bindFromMultiplicity(templateMultiplicityArguments.get(i), actualMultiplicityArguments.get(i), bindings);
        }
    }

    private static void bindFromMultiplicity(Multiplicity template, Multiplicity actual, MutableMap<String, int[]> bindings)
    {
        String parameter = (template == null) ? null : template._multiplicityParameter();
        if (parameter != null)
        {
            // A multiplicity that is itself a parameter cannot be resolved here
            bindings.put(parameter, ((actual == null) || (actual._multiplicityParameter() != null)) ? null : getBounds(actual));
        }
    }

    private static FunctionType getFunctionType(GenericType genericType)
    {
        // Function types appear as the first type argument of Function and its subtypes
        GenericType firstTypeArgument = genericType._typeArguments().getFirst();
        Type rawType = (firstTypeArgument == null) ? null : firstTypeArgument._rawType();
        return (rawType instanceof FunctionType) ? (FunctionType) rawType : null;
    }

    private static GenericType getGenericType(Object argument)
    {
        Object value = argument;
        if (value instanceof Iterable)
        {
            // Only a single value has a type to bind from. A lazy collection is left for the function to evaluate.
            if ((value instanceof LazyIterable) || !(value instanceof RichIterable) || (((RichIterable<?>) value).size() != 1))
            {
                return null;
            }
            value = ((RichIterable<?>) value).getAny();
        }
        return (value instanceof Any) ? ((Any) value)._classifierGenericType() : null;
    }

    private static int[] getSizeBounds(Object argument)
    {
        if (argument instanceof LazyIterable)
        {
            // Left for the function to evaluate, rather than evaluated twice
            return null;
        }
        int size = (argument == null) ? 0 : ((argument instanceof Iterable) ? Iterate.sizeOf((Iterable<?>) argument) : 1);
        return new int[]{size, size};
    }

    private static int[] getBounds(Multiplicity multiplicity)
    {
        MultiplicityValue lowerBound = multiplicity._lowerBound();
        MultiplicityValue upperBound = multiplicity._upperBound();
        Long lower = (lowerBound == null) ? null : lowerBound._value();
        Long upper = (upperBound == null) ? null : upperBound._value();
        return new int[]{(lower == null) ? 0 : lower.intValue(), (upper == null) ? -1 : upper.intValue()};
    }

    private static String getParameterName(InstanceValue multiplicityParameter)
    {
        Object name = multiplicityParameter._values().getAny();
        return (name instanceof CoreInstance) ? ((CoreInstance) name).getName() : String.valueOf(name);
    }
}
