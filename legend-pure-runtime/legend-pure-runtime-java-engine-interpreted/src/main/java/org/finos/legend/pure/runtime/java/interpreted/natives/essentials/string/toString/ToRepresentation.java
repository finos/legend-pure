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

package org.finos.legend.pure.runtime.java.interpreted.natives.essentials.string.toString;

import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.api.map.MutableMap;
import org.eclipse.collections.api.stack.MutableStack;
import org.finos.legend.pure.m3.compiler.Context;
import org.finos.legend.pure.m3.navigation.Instance;
import org.finos.legend.pure.m3.navigation.M3Paths;
import org.finos.legend.pure.m3.navigation.M3Properties;
import org.finos.legend.pure.m3.navigation.PackageableElement.PackageableElement;
import org.finos.legend.pure.m3.navigation.PrimitiveUtilities;
import org.finos.legend.pure.m3.navigation.ProcessorSupport;
import org.finos.legend.pure.m3.navigation.ValueSpecificationBootstrap;
import org.finos.legend.pure.m3.navigation.enumeration.Enumeration;
import org.finos.legend.pure.m3.navigation.measure.Measure;
import org.finos.legend.pure.m3.navigation.type.Type;
import org.finos.legend.pure.m4.ModelRepository;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.finos.legend.pure.m4.serialization.grammar.StringEscape;
import org.finos.legend.pure.runtime.java.interpreted.ExecutionSupport;
import org.finos.legend.pure.runtime.java.interpreted.VariableContext;
import org.finos.legend.pure.runtime.java.interpreted.natives.InstantiationContext;
import org.finos.legend.pure.runtime.java.interpreted.natives.NativeFunction;
import org.finos.legend.pure.runtime.java.interpreted.natives.essentials.meta.graph.ElementToPath;
import org.finos.legend.pure.runtime.java.interpreted.profiler.Profiler;

import java.util.Stack;

public class ToRepresentation extends NativeFunction
{
    private final ModelRepository repository;

    public ToRepresentation(ModelRepository repository)
    {
        this.repository = repository;
    }

    @Override
    public CoreInstance execute(ListIterable<? extends CoreInstance> params, Stack<MutableMap<String, CoreInstance>> resolvedTypeParameters, Stack<MutableMap<String, CoreInstance>> resolvedMultiplicityParameters, VariableContext variableContext, MutableStack<CoreInstance> functionExpressionCallStack, Profiler profiler, InstantiationContext instantiationContext, ExecutionSupport executionSupport, Context context, ProcessorSupport processorSupport)
    {
        // a quantity can arrive as the instance value that holds it, which has no further wrapper to take it out of
        CoreInstance param = params.get(0);
        CoreInstance value = Measure.isUnitInstance(param, processorSupport) ? param : Instance.getValueForMetaPropertyToOneResolved(param, M3Properties.values, processorSupport);
        return ValueSpecificationBootstrap.newStringLiteral(this.repository, toRepresentation(value, processorSupport), processorSupport);
    }

    /**
     * The Pure representation of a value: the form it takes in Pure source, when it has one.
     *
     * @param value            value
     * @param processorSupport processor support
     * @return Pure representation of the value
     */
    public static String toRepresentation(CoreInstance value, ProcessorSupport processorSupport)
    {
        if (Measure.isUnitInstance(value, processorSupport))
        {
            return toQuantityRepresentation(value, processorSupport);
        }
        CoreInstance type = processorSupport.getClassifier(value);
        if (Type.isPrimitiveType(type, processorSupport))
        {
            switch (type.getName())
            {
                case M3Paths.String:
                {
                    return StringEscape.escape(new StringBuilder(value.getName().length() + 2).append('\''), value.getName()).append('\'').toString();
                }
                case M3Paths.Boolean:
                case M3Paths.Integer:
                case M3Paths.Float:
                {
                    return value.getName();
                }
                case M3Paths.Decimal:
                {
                    return value.getName() + "D";
                }
                case M3Paths.LatestDate:
                {
                    return "%latest";
                }
                case M3Paths.Date:
                case M3Paths.StrictDate:
                case M3Paths.DateTime:
                case M3Paths.StrictTime:
                {
                    return "%" + value.getName();
                }
                case M3Paths.Byte:
                {
                    // no literal syntax: two hexadecimal digits in place of the id
                    return "<" + PrimitiveUtilities.byteToHexString(PrimitiveUtilities.getByteValue(value)) + " instanceOf " + M3Paths.Byte + ">";
                }
                default:
                {
                    // no literal syntax
                    return toInstanceOfRepresentation(value, type, processorSupport);
                }
            }
        }
        if (Enumeration.isEnumeration(type, processorSupport))
        {
            return ElementToPath.elementToPath(type, "::", false) + "." + value.getName();
        }
        if (Measure.isUnit(value, processorSupport))
        {
            return Measure.getUserPathForUnit(value);
        }
        if (PackageableElement.isPackageableElement(value, processorSupport) && (value.getValueForMetaPropertyToOne(M3Properties.name) != null))
        {
            return ElementToPath.elementToPath(value, "::", false);
        }
        return toInstanceOfRepresentation(value, type, processorSupport);
    }

    private static String toQuantityRepresentation(CoreInstance quantity, ProcessorSupport processorSupport)
    {
        // the number can be wrapped in a further instance value, as for getUnitValue
        CoreInstance number = Instance.getValueForMetaPropertyToOneResolved(quantity, M3Properties.values, M3Properties.values, processorSupport);
        if (number == null)
        {
            number = Instance.getValueForMetaPropertyToOneResolved(quantity, M3Properties.values, processorSupport);
        }
        CoreInstance unit = Instance.getValueForMetaPropertyToOneResolved(quantity, M3Properties.genericType, M3Properties.rawType, processorSupport);
        return toRepresentation(number, processorSupport) + " " + Measure.getUserPathForUnit(unit);
    }

    private static String toInstanceOfRepresentation(CoreInstance value, CoreInstance type, ProcessorSupport processorSupport)
    {
        String typePath = Measure.isUnit(type, processorSupport) ? Measure.getUserPathForUnit(type) : ElementToPath.elementToPath(type, "::", false);
        return "<" + value.getName() + " instanceOf " + typePath + ">";
    }
}
