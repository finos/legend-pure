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

package org.finos.legend.pure.runtime.java.compiled.generation.processors;

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Sets;
import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.set.SetIterable;
import org.finos.legend.pure.m3.navigation.Instance;
import org.finos.legend.pure.m3.navigation.M3Paths;
import org.finos.legend.pure.m3.navigation.M3Properties;
import org.finos.legend.pure.m3.navigation.PackageableElement.PackageableElement;
import org.finos.legend.pure.m3.navigation.PrimitiveUtilities;
import org.finos.legend.pure.m3.navigation.ProcessorSupport;
import org.finos.legend.pure.m3.navigation.function.FunctionDescriptor;
import org.finos.legend.pure.m3.navigation.generictype.GenericType;
import org.finos.legend.pure.m3.navigation.multiplicity.Multiplicity;
import org.finos.legend.pure.m3.navigation.type.Type;
import org.finos.legend.pure.m3.tools.JavaTools;
import org.finos.legend.pure.m3.tools.ListHelper;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.finos.legend.pure.runtime.java.compiled.generation.JavaPackageAndImportBuilder;
import org.finos.legend.pure.runtime.java.compiled.generation.ProcessorContext;
import org.finos.legend.pure.runtime.java.compiled.generation.processors.type.TypeProcessor;
import org.finos.legend.pure.runtime.java.compiled.generation.processors.valuespecification.ValueSpecificationProcessor;

import java.util.ArrayDeque;
import java.util.Deque;

public class FunctionProcessor
{
    /**
     * Suffix of the Java method for a function with multiplicity parameters that takes the lower and upper bound of
     * each, so that toMultiplicity can check a collection against a multiplicity parameter. The method without the
     * suffix leaves every multiplicity parameter unbound, for callers that cannot bind them, such as Java code.
     */
    public static final String WITH_MULT_PARAMS_SUFFIX = "$withMultParams";

    public static String processFunctionDefinition(CoreInstance functionDefinition, ProcessorContext processorContext, ProcessorSupport processorSupport)
    {
        CoreInstance functionType = processorSupport.function_getFunctionType(functionDefinition);
        String typeParams = functionType
                .getValueForMetaPropertyToMany(M3Properties.typeParameters)
                .collect(ci -> ci.getValueForMetaPropertyToOne(M3Properties.name).getName()).makeString(",");
        ListIterable<String> multiplicityParameters = getMultiplicityParameters(functionType);

        String content;
        SetIterable<String> previousMultiplicityParameters = processorContext.setMultiplicityParametersInScope(Sets.immutable.withAll(multiplicityParameters));
        try
        {
            content = processFunctionDefinitionContent(functionDefinition, functionDefinition, true, processorContext, processorSupport);
        }
        finally
        {
            processorContext.setMultiplicityParametersInScope(previousMultiplicityParameters);
        }

        String func;
        if (multiplicityParameters.isEmpty())
        {
            func = "public static " + (typeParams.isEmpty() ? "" : "<" + typeParams + "> ") + functionSignature(functionDefinition, false, true, false, "", processorContext, true) + "\n" +
                    "{\n" +
                    content + "\n" +
                    "}";
        }
        else
        {
            func = "public static " + (typeParams.isEmpty() ? "" : "<" + typeParams + "> ") + functionSignature(functionDefinition, false, true, false, "", processorContext, true) + "\n" +
                    "{\n" +
                    "return " + callWithMultParams(functionDefinition, typeParams, "", false, getUnboundMultiplicityArguments(multiplicityParameters), processorSupport) + ";\n" +
                    "}\n" +
                    "public static " + (typeParams.isEmpty() ? "" : "<" + typeParams + "> ") + functionSignature(functionDefinition, false, true, false, WITH_MULT_PARAMS_SUFFIX, multiplicityParameters, processorContext, true) + "\n" +
                    "{\n" +
                    content + "\n" +
                    "}";
        }

        // Constraints
        if (functionDefinition.getValueForMetaPropertyToMany(M3Properties.preConstraints).notEmpty() ||
                functionDefinition.getValueForMetaPropertyToMany(M3Properties.postConstraints).notEmpty())
        {
            String returnType = TypeProcessor.typeToJavaPrimitiveWithMul(Instance.getValueForMetaPropertyToOneResolved(functionType, M3Properties.returnType, processorSupport), Instance.getValueForMetaPropertyToOneResolved(functionType, M3Properties.returnMultiplicity, processorSupport), true, processorContext);
            ListIterable<? extends CoreInstance> preConstraints = functionDefinition.getValueForMetaPropertyToMany(M3Properties.preConstraints);
            ListIterable<? extends CoreInstance> postConstraints = functionDefinition.getValueForMetaPropertyToMany(M3Properties.postConstraints);
            ListIterable<? extends CoreInstance> params = Instance.getValueForMetaPropertyToManyResolved(functionType, M3Properties.parameters, processorSupport);
            String stringParams = params.collect(ci -> " _" + Instance.getValueForMetaPropertyToOneResolved(ci, M3Properties.name, processorContext.getSupport()).getName()).makeString(", ");

            String unboundExecutor = "";
            String executorSignature = functionSignature(functionDefinition, true, true, false, "_withConstraints", processorContext, true);
            String functionCall = IdBuilder.sourceToId(functionDefinition.getSourceInformation()) + "." + functionNameToJava(functionDefinition) + "(" + functionType.getValueForMetaPropertyToMany("parameters").collect(ci -> "_" + ci.getValueForMetaPropertyToOne(M3Properties.name).getName()).makeString(", ") + ", es)";
            if (multiplicityParameters.notEmpty())
            {
                unboundExecutor = "public static " + (typeParams.isEmpty() ? "" : "<" + typeParams + "> ") + executorSignature + "\n" +
                        "{\n" +
                        "return " + callWithMultParams(functionDefinition, typeParams, "_withConstraints", true, getUnboundMultiplicityArguments(multiplicityParameters), processorSupport) + ";\n" +
                        "}\n";
                executorSignature = functionSignature(functionDefinition, true, true, false, "_withConstraints" + WITH_MULT_PARAMS_SUFFIX, multiplicityParameters, processorContext, true);
                functionCall = callWithMultParams(functionDefinition, typeParams, "", false, multiplicityParameters.flatCollect(p -> Lists.immutable.with(multiplicityLowerBoundVariable(p), multiplicityUpperBoundVariable(p))), processorSupport);
            }

            String executor = unboundExecutor + "public static " + (typeParams.isEmpty() ? "" : "<" + typeParams + "> ") + executorSignature + "\n" +
                    "{\n" +
                    preConstraints.collect(constraint ->
                    {
                        CoreInstance definition = Instance.getValueForMetaPropertyToOneResolved(constraint, M3Properties.functionDefinition, processorContext.getSupport());
                        String eval = "(Boolean) " + ValueSpecificationProcessor.createFunctionForLambda(constraint, definition, processorContext.getSupport(), processorContext) + ".execute(Lists.mutable.with(" + stringParams + "),es)";
                        String ruleId = Instance.getValueForMetaPropertyToOneResolved(constraint, M3Properties.name, processorContext.getSupport()).getName();
                        return "if(! (" + eval + ")){throw new org.finos.legend.pure.m3.exception.PureExecutionException(_sourceInformation, \"Constraint (PRE):[" + ruleId + "] violated. (Function:" + functionDefinition.getName() + ")\");}\n";
                    }).makeString("") +
                    "     final " + returnType + " _return = " + functionCall + ";\n" +

                    postConstraints.collect(constraint ->
                    {
                        CoreInstance definition = Instance.getValueForMetaPropertyToOneResolved(constraint, M3Properties.functionDefinition, processorContext.getSupport());
                        String eval = "(Boolean) " + ValueSpecificationProcessor.createFunctionForLambda(constraint, definition, processorContext.getSupport(), processorContext) + ".execute(Lists.mutable.with(" + stringParams + ",_return),es)";
                        String ruleId = Instance.getValueForMetaPropertyToOneResolved(constraint, M3Properties.name, processorContext.getSupport()).getName();
                        return "if(! (" + eval + ")){throw new org.finos.legend.pure.m3.exception.PureExecutionException(_sourceInformation, \"Constraint (POST):[" + ruleId + "] violated. (Function:" + functionDefinition.getName() + ")\");}\n";
                    }).makeString("") +

                    "return _return;" +
                    "}";
            func += executor;
        }
        processorContext.registerFunctionDefinition(functionDefinition, func);
        return func;
    }


    public static String functionSignature(CoreInstance func, boolean addSourceInformation, boolean fullName, boolean tail, String suffix, ProcessorContext processorContext, boolean typeParams)
    {
        return functionSignature(func, addSourceInformation, fullName, tail, suffix, Lists.immutable.empty(), processorContext, typeParams);
    }

    private static String functionSignature(CoreInstance func, boolean addSourceInformation, boolean fullName, boolean tail, String suffix, ListIterable<String> multiplicityParameters, ProcessorContext processorContext, boolean typeParams)
    {
        ProcessorSupport processorSupport = processorContext.getSupport();
        CoreInstance functionType = processorSupport.function_getFunctionType(func);
        ListIterable<? extends CoreInstance> params = Instance.getValueForMetaPropertyToManyResolved(functionType, M3Properties.parameters, processorSupport);

        MutableList<String> stringParamsItems = (tail ? ListHelper.tail(params) : params).collect(ci -> "final " + TypeProcessor.typeToJavaPrimitiveWithMul(Instance.getValueForMetaPropertyToOneResolved(ci, M3Properties.genericType, processorSupport), Instance.getValueForMetaPropertyToOneResolved(ci, M3Properties.multiplicity, processorSupport), typeParams, processorContext) + " _" + Instance.getValueForMetaPropertyToOneResolved(ci, M3Properties.name, processorSupport).getName()).toList();
        if (Instance.instanceOf(func, M3Paths.QualifiedProperty, processorSupport))
        {
            ListIterable<? extends CoreInstance> typeVariableValues = params.get(0).getValueForMetaPropertyToOne(M3Properties.genericType).getValueForMetaPropertyToMany(M3Properties.typeVariableValues);
            stringParamsItems = stringParamsItems.subList(typeVariableValues.size(), stringParamsItems.size());
        }
        for (String multiplicityParameter : multiplicityParameters)
        {
            stringParamsItems.add("final int " + multiplicityLowerBoundVariable(multiplicityParameter));
            stringParamsItems.add("final int " + multiplicityUpperBoundVariable(multiplicityParameter));
        }
        String stringParams = stringParamsItems.makeString(", ");

        return TypeProcessor.typeToJavaPrimitiveWithMul(Instance.getValueForMetaPropertyToOneResolved(functionType, M3Properties.returnType, processorSupport), Instance.getValueForMetaPropertyToOneResolved(functionType, M3Properties.returnMultiplicity, processorSupport), typeParams, processorContext) + " " + (fullName ? functionNameToJava(func) : JavaTools.makeValidJavaIdentifier(func.getValueForMetaPropertyToOne(M3Properties.functionName).getName())) + suffix + "(" +

                (addSourceInformation ? "org.finos.legend.pure.m4.coreinstance.SourceInformation _sourceInformation" + (stringParams.isEmpty() ? "" : ",") : "") +
                stringParams
                + (stringParams.isEmpty() && !addSourceInformation ? "" : ",") + "final ExecutionSupport es"
                + ")";
    }

    public static String buildExternalizableFunction(CoreInstance function, ProcessorContext processorContext)
    {
        ProcessorSupport processorSupport = processorContext.getSupport();
        CoreInstance functionType = processorSupport.function_getFunctionType(function);

        StringBuilder builder = new StringBuilder(512);

        ListIterable<? extends CoreInstance> parameters = functionType.getValueForMetaPropertyToMany(M3Properties.parameters);
        CoreInstance returnType = Instance.getValueForMetaPropertyToOneResolved(functionType, M3Properties.returnType, processorSupport);
        CoreInstance returnMultiplicity = Instance.getValueForMetaPropertyToOneResolved(functionType, M3Properties.returnMultiplicity, processorSupport);

        builder.append("    /**\n");
        builder.append("     * ");
        FunctionDescriptor.writeFunctionDescriptor(builder, function, processorSupport);
        builder.append('\n');
        builder.append("     */\n");
        builder.append("    public static ");
        builder.append(TypeProcessor.typeToJavaPrimitiveWithMul(returnType, returnMultiplicity, false, processorContext));
        builder.append(' ');
        builder.append(JavaTools.makeValidJavaIdentifier(PrimitiveUtilities.getStringValue(function.getValueForMetaPropertyToOne(M3Properties.functionName))));
        builder.append('(');
        boolean first = true;
        for (CoreInstance parameter : parameters)
        {
            if (first)
            {
                first = false;
            }
            else
            {
                builder.append(", ");
            }
            CoreInstance type = Instance.getValueForMetaPropertyToOneResolved(parameter, M3Properties.genericType, processorSupport);
            CoreInstance multiplicity = Instance.getValueForMetaPropertyToOneResolved(parameter, M3Properties.multiplicity, processorSupport);
            builder.append(TypeProcessor.typeToJavaPrimitiveWithMul(type, multiplicity, false, processorContext));
            builder.append(' ');
            builder.append(JavaTools.makeValidJavaIdentifier(PrimitiveUtilities.getStringValue(parameter.getValueForMetaPropertyToOne(M3Properties.name)), "_"));
        }
        builder.append(")\n    {\n");
        for (CoreInstance parameter : parameters)
        {
            CoreInstance multiplicity = Instance.getValueForMetaPropertyToOneResolved(parameter, M3Properties.multiplicity, processorSupport);
            if (Multiplicity.isToOne(multiplicity, true))
            {
                if (!TypeProcessor.isJavaPrimitivePossible(parameter.getValueForMetaPropertyToOne(M3Properties.genericType), processorSupport))
                {
                    String parameterName = JavaTools.makeValidJavaIdentifier(PrimitiveUtilities.getStringValue(parameter.getValueForMetaPropertyToOne(M3Properties.name)), "_");
                    builder.append("        if (").append(parameterName).append(" == null)\n");
                    builder.append("        {\n");
                    builder.append("            throw new IllegalArgumentException(\"").append(parameterName).append(" may not be null\");\n");
                    builder.append("        }\n");
                }
            }
            else if (Multiplicity.isZeroToMany(multiplicity))
            {
                String parameterName = JavaTools.makeValidJavaIdentifier(PrimitiveUtilities.getStringValue(parameter.getValueForMetaPropertyToOne(M3Properties.name)), "_");
                builder.append("        if (").append(parameterName).append(" == null)\n");
                builder.append("        {\n");
                builder.append("            ").append(parameterName).append(" = Lists.immutable.empty();\n");
                builder.append("        }\n");
            }
        }
        builder.append("        try\n");
        builder.append("        {\n");
        builder.append("            return ");
        builder.append(JavaPackageAndImportBuilder.rootPackage());
        builder.append('.');
        builder.append(IdBuilder.sourceToId(function.getSourceInformation()));
        builder.append('.');
        writeJavaFunctionName(builder, function);
        builder.append('(');
        for (CoreInstance parameter : parameters)
        {
            builder.append(JavaTools.makeValidJavaIdentifier(PrimitiveUtilities.getStringValue(parameter.getValueForMetaPropertyToOne(M3Properties.name)), "_"));
            builder.append(", ");
        }
        builder.append("_getExecutionSupport());\n");
        builder.append("        }\n");
        builder.append("        catch (Exception ex)\n");
        builder.append("        {\n");
        builder.append("            PureException pureException = PureException.findPureException(ex);\n");
        builder.append("            if (pureException != null)\n");
        builder.append("            {\n");
        builder.append("                throw pureException;\n");
        builder.append("            }\n");
        builder.append("            if (ex instanceof RuntimeException)\n");
        builder.append("            {\n");
        builder.append("                throw (RuntimeException)ex;\n");
        builder.append("            }\n");
        builder.append("            throw new RuntimeException(\"Unexpected error executing function ").append(FunctionDescriptor.getFunctionDescriptor(function, processorSupport)).append("\" , ex);\n");
        builder.append("        }\n");
        builder.append("    }");
        return builder.toString();
    }

    public static String functionNameToJava(CoreInstance function)
    {
        return PackageableElement.getSystemPathForPackageableElement(function, "_").replace('~', '$');
    }

    /**
     * Get the names of the multiplicity parameters of a function type, in order.
     *
     * @param functionType function type
     * @return multiplicity parameter names
     */
    public static ListIterable<String> getMultiplicityParameters(CoreInstance functionType)
    {
        return functionType.getValueForMetaPropertyToMany(M3Properties.multiplicityParameters).collect(p -> p.getValueForMetaPropertyToOne(M3Properties.values).getName());
    }

    /**
     * Get the name of the Java variable for the lower bound of a multiplicity parameter.
     *
     * @param multiplicityParameter multiplicity parameter name
     * @return Java variable name
     */
    public static String multiplicityLowerBoundVariable(String multiplicityParameter)
    {
        return "_" + multiplicityParameter + "$lower";
    }

    /**
     * Get the name of the Java variable for the upper bound of a multiplicity parameter, which is -1 for no upper
     * bound.
     *
     * @param multiplicityParameter multiplicity parameter name
     * @return Java variable name
     */
    public static String multiplicityUpperBoundVariable(String multiplicityParameter)
    {
        return "_" + multiplicityParameter + "$upper";
    }

    /**
     * Get the bounds that a call passes for the multiplicity parameters of the function it calls, as Java arguments.
     * A multiplicity parameter bound to a concrete multiplicity at the call passes its bounds. One bound to a
     * multiplicity parameter of the code around the call passes that parameter's bounds, and any other is unbound.
     *
     * @param functionExpression call
     * @param functionType       function type of the function called
     * @param processorContext   processor context
     * @return the Java arguments, or null if the call binds no multiplicity parameter
     */
    public static ListIterable<String> processMultiplicityArguments(CoreInstance functionExpression, CoreInstance functionType, ProcessorContext processorContext)
    {
        ListIterable<String> multiplicityParameters = getMultiplicityParameters(functionType);
        if (multiplicityParameters.isEmpty())
        {
            return null;
        }
        ListIterable<? extends CoreInstance> multiplicities = Instance.getValueForMetaPropertyToManyResolved(functionExpression, M3Properties.resolvedMultiplicityParameters, processorContext.getSupport());
        if (multiplicities.size() != multiplicityParameters.size())
        {
            return null;
        }

        SetIterable<String> inScope = processorContext.getMultiplicityParametersInScope();
        MutableList<String> arguments = Lists.mutable.ofInitialCapacity(2 * multiplicities.size());
        boolean anyBound = false;
        for (CoreInstance multiplicity : multiplicities)
        {
            if (Multiplicity.isMultiplicityConcrete(multiplicity))
            {
                int lowerBound = Multiplicity.multiplicityLowerBoundToInt(multiplicity);
                int upperBound = Multiplicity.multiplicityUpperBoundToInt(multiplicity);
                arguments.add(Integer.toString(lowerBound));
                arguments.add(Integer.toString(upperBound));
                anyBound |= (lowerBound != 0) || (upperBound != -1);
            }
            else
            {
                String multiplicityParameter = Multiplicity.getMultiplicityParameter(multiplicity);
                if (inScope.contains(multiplicityParameter))
                {
                    arguments.add(multiplicityLowerBoundVariable(multiplicityParameter));
                    arguments.add(multiplicityUpperBoundVariable(multiplicityParameter));
                    anyBound = true;
                }
                else
                {
                    arguments.add("0");
                    arguments.add("-1");
                }
            }
        }
        return anyBound ? arguments : null;
    }

    /**
     * Whether the code generated for a lambda reads the bounds of any of the given multiplicity parameters, so that
     * it must be generated where they are in scope.
     *
     * @param lambda                 lambda
     * @param multiplicityParameters multiplicity parameters
     * @param processorSupport       processor support
     * @return whether the lambda reads the bounds of any of the multiplicity parameters
     */
    public static boolean usesMultiplicityParameters(CoreInstance lambda, SetIterable<String> multiplicityParameters, ProcessorSupport processorSupport)
    {
        if (multiplicityParameters.isEmpty())
        {
            return false;
        }

        Deque<CoreInstance> deque = new ArrayDeque<>();
        Instance.getValueForMetaPropertyToManyResolved(lambda, M3Properties.expressionSequence, processorSupport).forEach(deque::add);
        while (!deque.isEmpty())
        {
            CoreInstance node = deque.poll();
            if (processorSupport.instance_instanceOf(node, M3Paths.FunctionExpression))
            {
                for (CoreInstance multiplicity : Instance.getValueForMetaPropertyToManyResolved(node, M3Properties.resolvedMultiplicityParameters, processorSupport))
                {
                    if (!Multiplicity.isMultiplicityConcrete(multiplicity) && multiplicityParameters.contains(Multiplicity.getMultiplicityParameter(multiplicity)))
                    {
                        return true;
                    }
                }
                Instance.getValueForMetaPropertyToManyResolved(node, M3Properties.parametersValues, processorSupport).forEach(deque::add);
            }
            else if (processorSupport.instance_instanceOf(node, M3Paths.InstanceValue))
            {
                for (CoreInstance value : Instance.getValueForMetaPropertyToManyResolved(node, M3Properties.values, processorSupport))
                {
                    if (processorSupport.instance_instanceOf(value, M3Paths.LambdaFunction))
                    {
                        Instance.getValueForMetaPropertyToManyResolved(value, M3Properties.expressionSequence, processorSupport).forEach(deque::add);
                    }
                    else if (processorSupport.instance_instanceOf(value, M3Paths.ValueSpecification))
                    {
                        deque.add(value);
                    }
                    else if (processorSupport.instance_instanceOf(value, M3Paths.KeyExpression))
                    {
                        deque.add(Instance.getValueForMetaPropertyToOneResolved(value, M3Properties.expression, processorSupport));
                    }
                }
            }
        }
        return false;
    }

    private static ListIterable<String> getUnboundMultiplicityArguments(ListIterable<String> multiplicityParameters)
    {
        return multiplicityParameters.flatCollect(p -> Lists.immutable.with("0", "-1"));
    }

    private static String callWithMultParams(CoreInstance functionDefinition, String typeParams, String suffix, boolean addSourceInformation, ListIterable<String> multiplicityArguments, ProcessorSupport processorSupport)
    {
        MutableList<String> arguments = Lists.mutable.empty();
        if (addSourceInformation)
        {
            arguments.add("_sourceInformation");
        }
        Instance.getValueForMetaPropertyToManyResolved(processorSupport.function_getFunctionType(functionDefinition), M3Properties.parameters, processorSupport)
                .collect(p -> "_" + Instance.getValueForMetaPropertyToOneResolved(p, M3Properties.name, processorSupport).getName(), arguments);
        arguments.addAllIterable(multiplicityArguments);
        arguments.add("es");
        return IdBuilder.sourceToId(functionDefinition.getSourceInformation()) + "." + (typeParams.isEmpty() ? "" : "<" + typeParams + ">") + functionNameToJava(functionDefinition) + suffix + WITH_MULT_PARAMS_SUFFIX + arguments.makeString("(", ", ", ")");
    }

    public static void writeJavaFunctionName(StringBuilder builder, CoreInstance function)
    {
        PackageableElement.writeSystemPathForPackageableElement(builder, function, "_");
    }

    public static String processFunctionDefinitionContent(CoreInstance topLevelElement, CoreInstance functionDefinition, boolean returnValue, ProcessorContext processorContext, ProcessorSupport processorSupport)
    {
        ProcessorSupport support = processorContext.getSupport();

        CoreInstance functionType = support.function_getFunctionType(functionDefinition);
        CoreInstance returnMultiplicity = Instance.getValueForMetaPropertyToOneResolved(functionType, M3Properties.returnMultiplicity, processorSupport);
        CoreInstance returnGenericType = Instance.getValueForMetaPropertyToOneResolved(functionType, M3Properties.returnType, processorSupport);

        ListIterable<? extends CoreInstance> expressionSequence = Instance.getValueForMetaPropertyToManyResolved(functionDefinition, M3Properties.expressionSequence, processorSupport);
        int expressionCount = expressionSequence.size();
        MutableList<String> transformed = Lists.mutable.ofInitialCapacity(expressionCount);
        for (int i = 0; i < expressionCount - 1; i++)
        {
            if (isIfExpression(expressionSequence.get(i), processorSupport) || isMatchExpression(expressionSequence.get(i), processorSupport))
            {
                transformed.add("Object unreferenced" + (isIfExpression(expressionSequence.get(i), processorSupport) ? "IfExpr_" : "MatchExpr_") + i + " = " + ValueSpecificationProcessor.processValueSpecification(topLevelElement, expressionSequence.get(i), true, processorContext));
            }
            else
            {
                String processed = ValueSpecificationProcessor.processValueSpecification(topLevelElement, expressionSequence.get(i), true, processorContext);
                transformed.add(shouldAssignToUnreferencedVariable(expressionSequence.get(i), processorSupport) ? "Object unreferenced" + i + " = " + processed : processed);
            }
        }

        CoreInstance lastExpression = expressionSequence.getLast();
        if (isLetFunctionExpression(lastExpression, processorSupport))
        {
            CoreInstance letRightSide = Instance.getValueForMetaPropertyToManyResolved(lastExpression, M3Properties.parametersValues, processorSupport).getLast();
            transformed.add(ValueSpecificationProcessor.possiblyConvertProcessedValueSpecificationToCollection(ValueSpecificationProcessor.processValueSpecification(topLevelElement, letRightSide, false, processorContext), returnMultiplicity, returnGenericType, processorContext.getSupport().valueSpecification_instanceOf(letRightSide, M3Paths.Nil) && returnGenericType != null && GenericType.isGenericTypeConcrete(returnGenericType), processorContext));
        }
        else
        {
            transformed.add(ValueSpecificationProcessor.possiblyConvertProcessedValueSpecificationToCollection(ValueSpecificationProcessor.processValueSpecification(topLevelElement, lastExpression, false, processorContext), returnMultiplicity, returnGenericType, processorContext.getSupport().valueSpecification_instanceOf(lastExpression, M3Paths.Nil) && returnGenericType != null && GenericType.isGenericTypeConcrete(returnGenericType), processorContext));
        }

        String body = ListHelper.init(transformed).makeString(";\n");

        if (returnValue)
        {
            body += (body.isEmpty() ? "" : ";\n") + "return " + transformed.getLast() + ";";
        }
        else
        {
            // No return value means no ";" (used in "bool?val1:val2" case)
            body += transformed.getLast();
        }
        return body;
    }

    private static boolean isIfExpression(CoreInstance expression, ProcessorSupport processorSupport)
    {
        return Instance.getValueForMetaPropertyToOneResolved(expression, M3Properties.func, processorSupport) != null && "if_Boolean_1__Function_1__Function_1__T_m_".equals(Instance.getValueForMetaPropertyToOneResolved(expression, M3Properties.func, processorSupport).getName());
    }

    private static boolean isMatchExpression(CoreInstance expression, ProcessorSupport processorSupport)
    {
        return Instance.getValueForMetaPropertyToOneResolved(expression, M3Properties.func, processorSupport) != null && "match_Any_MANY__Function_$1_MANY$__T_m_".equals(Instance.getValueForMetaPropertyToOneResolved(expression, M3Properties.func, processorSupport).getName());
    }

    public static boolean isLetFunctionExpression(CoreInstance expression, ProcessorSupport processorSupport)
    {
        return Instance.getValueForMetaPropertyToOneResolved(expression, M3Properties.func, processorSupport) != null && "letFunction_String_1__T_m__T_m_".equals(Instance.getValueForMetaPropertyToOneResolved(expression, M3Properties.func, processorSupport).getName());
    }

    public static boolean isNilReturnTypeFunctionExpression(CoreInstance expression, ProcessorSupport processorSupport)
    {
        CoreInstance func = Instance.getValueForMetaPropertyToOneResolved(expression, M3Properties.func, processorSupport);
        if (func != null)
        {
            CoreInstance returnGT = Instance.getValueForMetaPropertyToOneResolved(processorSupport.function_getFunctionType(func), M3Properties.returnType, processorSupport);
            CoreInstance returnType = Instance.getValueForMetaPropertyToOneResolved(returnGT, M3Properties.rawType, processorSupport);
            return Type.isBottomType(returnType, processorSupport);
        }
        return false;
    }

    private static boolean isEvalExpression(CoreInstance expression, ProcessorSupport processorSupport)
    {
        CoreInstance func = Instance.getValueForMetaPropertyToOneResolved(expression, M3Properties.func, processorSupport);
        return (func != null) && func.getName().startsWith("eval_Function_1__");
    }

    private static boolean shouldAssignToUnreferencedVariable(CoreInstance expression, ProcessorSupport processorSupport)
    {
        return processorSupport.instance_instanceOf(expression, M3Paths.VariableExpression) || processorSupport.instance_instanceOf(expression, M3Paths.InstanceValue) || isEvalExpression(expression, processorSupport);
    }
}
