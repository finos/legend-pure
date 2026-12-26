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

package org.finos.legend.pure.m3.navigation.generictype;

import org.eclipse.collections.api.block.HashingStrategy;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.map.MapIterable;
import org.eclipse.collections.api.map.MutableMap;
import org.eclipse.collections.api.set.MutableSet;
import org.eclipse.collections.impl.factory.HashingStrategySets;
import org.finos.legend.pure.m3.navigation.Instance;
import org.finos.legend.pure.m3.navigation.M3Paths;
import org.finos.legend.pure.m3.navigation.M3Properties;
import org.finos.legend.pure.m3.navigation.PrimitiveUtilities;
import org.finos.legend.pure.m3.navigation.ProcessorSupport;
import org.finos.legend.pure.m3.navigation.function.FunctionType;
import org.finos.legend.pure.m3.navigation.multiplicity.Multiplicity;
import org.finos.legend.pure.m3.navigation.relation._RelationType;
import org.finos.legend.pure.m3.navigation.type.Type;
import org.finos.legend.pure.m3.navigation.typeparameter.TypeParameter;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.finos.legend.pure.m4.coreinstance.SourceInformation;

import java.util.Objects;

public class Support
{
    static void resolveTypeArgumentsForGenericTypeToFindUsingInheritanceTree(GenericTypeWithXArguments current, GenericTypeWithXArguments multis, CoreInstance genericTypeToFind, MutableList<GenericTypeWithXArguments> results, ProcessorSupport processorSupport)
    {
        CoreInstance currentRawType = Instance.getValueForMetaPropertyToOneResolved(current.getGenericType(), M3Properties.rawType, processorSupport);
        CoreInstance rawTypeToFind = Instance.getValueForMetaPropertyToOneResolved(genericTypeToFind, M3Properties.rawType, processorSupport);
        if (currentRawType == rawTypeToFind || (_RelationType.isRelationType(currentRawType, processorSupport) && _RelationType.isRelationType(rawTypeToFind, processorSupport)))
        {
            results.add(current);
        }

        currentRawType.getValueForMetaPropertyToMany(M3Properties.generalizations).forEach(generalization ->
        {
            CoreInstance superType = Instance.getValueForMetaPropertyToOneResolved(generalization, M3Properties.general, processorSupport);
            GenericTypeWithXArguments generalMulti = new GenericTypeWithXArguments(superType, GenericType.bindMultiplicityParametersToMultiplicityArguments(superType, multis.getArgumentsByParameterName(), processorSupport));
            GenericTypeWithXArguments general = new GenericTypeWithXArguments(superType, GenericType.bindTypeParametersToTypeArguments(superType, current.getArgumentsByParameterName(), multis.getArgumentsByParameterName(), processorSupport));
            resolveTypeArgumentsForGenericTypeToFindUsingInheritanceTree(general, generalMulti, genericTypeToFind, results, processorSupport);
        });
    }

    static void resolveMultiplicityArgumentsForGenericTypeToFindUsingInheritanceTree(GenericTypeWithXArguments current, CoreInstance rawTypeToFind, MutableList<GenericTypeWithXArguments> results, ProcessorSupport processorSupport)
    {
        CoreInstance currentRawType = Instance.getValueForMetaPropertyToOneResolved(current.getGenericType(), M3Properties.rawType, processorSupport);
        if (currentRawType == rawTypeToFind || (_RelationType.isRelationType(currentRawType, processorSupport) && _RelationType.isRelationType(rawTypeToFind, processorSupport)))
        {
            results.add(current);
        }

        currentRawType.getValueForMetaPropertyToMany(M3Properties.generalizations).forEach(generalization ->
        {
            CoreInstance superType = Instance.getValueForMetaPropertyToOneResolved(generalization, M3Properties.general, processorSupport);
            GenericTypeWithXArguments general = new GenericTypeWithXArguments(superType, GenericType.bindMultiplicityParametersToMultiplicityArguments(superType, current.getArgumentsByParameterName(), processorSupport));
            resolveMultiplicityArgumentsForGenericTypeToFindUsingInheritanceTree(general, rawTypeToFind, results, processorSupport);
        });
    }

    static CoreInstance reprocessGenericTypeHavingNonConcreteTypeArguments(CoreInstance source, MapIterable<String, CoreInstance> genericTypeByTypeParameterNames, MapIterable<String, CoreInstance> sourceMulBinding, ProcessorSupport processorSupport)
    {
        CoreInstance result = processorSupport.newGenericType(source.getSourceInformation(), source, false);
        CoreInstance sourceRawType = source.getValueForMetaPropertyToOne(M3Properties.rawType);
        Instance.addValueToProperty(result, M3Properties.rawType, sourceRawType, processorSupport);
        Instance.getValueForMetaPropertyToManyResolved(source, M3Properties.typeArguments, processorSupport).forEach(typeArgument -> Instance.addValueToProperty(result, M3Properties.typeArguments, GenericType.makeTypeArgumentAsConcreteAsPossible(typeArgument, genericTypeByTypeParameterNames, sourceMulBinding, processorSupport), processorSupport));
        Instance.getValueForMetaPropertyToManyResolved(source, M3Properties.multiplicityArguments, processorSupport).forEach(multiplicityArgument -> Instance.addValueToProperty(result, M3Properties.multiplicityArguments, Multiplicity.makeMultiplicityAsConcreteAsPossible(multiplicityArgument, sourceMulBinding), processorSupport));
        Instance.getValueForMetaPropertyToManyResolved(source, M3Properties.typeVariableValues, processorSupport).forEach(tvv -> Instance.addValueToProperty(result, M3Properties.typeVariableValues, tvv, processorSupport));
        return result;
    }

    static CoreInstance reprocessFunctionTypeReplaceTypeParamsByConcreteTypes(CoreInstance genericFunctionType, MapIterable<String, CoreInstance> resolved, MapIterable<String, CoreInstance> sourceMulBinding, ProcessorSupport processorSupport)
    {
        CoreInstance functionType = Instance.getValueForMetaPropertyToOneResolved(genericFunctionType, M3Properties.rawType, processorSupport);
        CoreInstance newFunctionType = processorSupport.newCoreInstance(functionType.getName(), processorSupport.getClassifier(functionType), functionType.getSourceInformation());

        functionType.getValueForMetaPropertyToMany(M3Properties.parameters).forEach(parameter ->
        {
            CoreInstance genericType = parameter.getValueForMetaPropertyToOne(M3Properties.genericType);
            CoreInstance multiplicity = Instance.getValueForMetaPropertyToOneResolved(parameter, M3Properties.multiplicity, processorSupport);
            if (genericType == null)
            {
                CoreInstance newParameter = processorSupport.newCoreInstance(parameter.getName(), M3Paths.VariableExpression, null);
                Instance.addValueToProperty(newParameter, M3Properties.name, parameter.getValueForMetaPropertyToOne(M3Properties.name), processorSupport);
                Instance.addValueToProperty(newFunctionType, M3Properties.parameters, newParameter, processorSupport);
            }
            else if (GenericType.isGenericTypeFullyConcrete(genericType, processorSupport) && Multiplicity.isMultiplicityConcrete(multiplicity))
            {
                Instance.addValueToProperty(newFunctionType, M3Properties.parameters, parameter, processorSupport);
            }
            else
            {
                CoreInstance newParameter = processorSupport.newCoreInstance(parameter.getName(), M3Paths.VariableExpression, null);
                Instance.addValueToProperty(newParameter, M3Properties.name, parameter.getValueForMetaPropertyToOne(M3Properties.name), processorSupport);
                Instance.addValueToProperty(newParameter, M3Properties.multiplicity, Multiplicity.makeMultiplicityAsConcreteAsPossible(multiplicity, sourceMulBinding), processorSupport);
                Instance.addValueToProperty(newParameter, M3Properties.genericType, GenericType.makeTypeArgumentAsConcreteAsPossible(genericType, resolved, sourceMulBinding, processorSupport), processorSupport);
                Instance.addValueToProperty(newFunctionType, M3Properties.parameters, newParameter, processorSupport);
            }
        });
        Instance.addValueToProperty(newFunctionType, M3Properties.returnType, GenericType.makeTypeArgumentAsConcreteAsPossible(functionType.getValueForMetaPropertyToOne(M3Properties.returnType), resolved, sourceMulBinding, processorSupport), processorSupport);
        Instance.addValueToProperty(newFunctionType, M3Properties.returnMultiplicity, Multiplicity.makeMultiplicityAsConcreteAsPossible(Instance.getValueForMetaPropertyToOneResolved(functionType, M3Properties.returnMultiplicity, processorSupport), sourceMulBinding), processorSupport);

        return Type.wrapGenericType(newFunctionType, processorSupport);
    }


    static boolean isCovariant(CoreInstance genericType, CoreInstance otherGenericType, ProcessorSupport processorSupport)
    {
        return testVariance(genericType, otherGenericType, true, processorSupport);
    }

    static boolean isContravariant(CoreInstance genericType, CoreInstance otherGenericType, ProcessorSupport processorSupport)
    {
        return testVariance(genericType, otherGenericType, false, processorSupport);
    }

    static boolean testVariance(CoreInstance genericType, CoreInstance otherGenericType, boolean covariant, ProcessorSupport processorSupport)
    {
        if (GenericType.genericTypesEqual(genericType, otherGenericType, processorSupport))
        {
            return true;
        }

        boolean genericTypeIsConcrete = GenericType.isGenericTypeConcrete(genericType);
        boolean otherIsConcrete = GenericType.isGenericTypeConcrete(otherGenericType);
        if (!genericTypeIsConcrete || !otherIsConcrete)
        {

            boolean a = !genericTypeIsConcrete && !otherIsConcrete && Objects.equals(GenericType.getTypeParameterName(genericType), GenericType.getTypeParameterName(otherGenericType));
            boolean b = genericTypeIsConcrete && (covariant ? "Any" : "Nil").equals(Instance.getValueForMetaPropertyToOneResolved(genericType, M3Properties.rawType, processorSupport).getName()) ||
                    otherIsConcrete && (covariant ? "Any" : "Nil").equals(Instance.getValueForMetaPropertyToOneResolved(otherGenericType, M3Properties.rawType, processorSupport).getName());
            // Use case b manages Comparison between Property<Employee, Any> (coming from the properties class def) and Property<Employee, T>  (coming fom a specific property added having T as a return type)
            // In this context we don't even know T .. we just want to add the property to the class (not even instantiated)
            // We check Any only but we should check the range of T at one point (T extends Vehicle for example ...)
            return a || b || !GenericType.isGenericTypeConcrete(otherGenericType);
        }

        CoreInstance genericTypeRawType = Instance.getValueForMetaPropertyToOneResolved(genericType, M3Properties.rawType, processorSupport);
        CoreInstance otherGenericTypeRawType = Instance.getValueForMetaPropertyToOneResolved(otherGenericType, M3Properties.rawType, processorSupport);

        if (!covariant && Type.isBottomType(otherGenericTypeRawType, processorSupport))
        {
            return true;
        }

        boolean basicTypeTest = covariant ?
                processorSupport.type_subTypeOf(genericTypeRawType, otherGenericTypeRawType) :
                processorSupport.type_subTypeOf(otherGenericTypeRawType, genericTypeRawType);
        if (!basicTypeTest)
        {
            return false;
        }

        if (covariant)
        {
            ListIterable<? extends CoreInstance> otherTypeArguments = Instance.getValueForMetaPropertyToManyResolved(otherGenericType, M3Properties.typeArguments, processorSupport);
            if (otherTypeArguments.notEmpty())
            {
                GenericTypeWithXArguments homogenizedTypeArgs = GenericType.resolveClassTypeParameterUsingInheritance(genericType, otherGenericType, processorSupport);
                ListIterable<? extends CoreInstance> otherTypeParameters = otherGenericTypeRawType.getValueForMetaPropertyToMany(M3Properties.typeParameters);
                for (int i = 0; i < otherTypeArguments.size(); i++)
                {
                    CoreInstance otherTypeParameter = otherTypeParameters.get(i);
                    boolean isCovariant = TypeParameter.isCovariant(otherTypeParameter);
                    String otherTypeParameterName = PrimitiveUtilities.getStringValue(otherTypeParameter.getValueForMetaPropertyToOne(M3Properties.name));
                    if (!GenericType.isGenericCompatibleWith(homogenizedTypeArgs.getArgumentByParameterName(otherTypeParameterName), otherTypeArguments.get(i), isCovariant, processorSupport))
                    {
                        return false;
                    }
                }
            }
        }
        else
        {
            ListIterable<? extends CoreInstance> typeArguments = Instance.getValueForMetaPropertyToManyResolved(genericType, M3Properties.typeArguments, processorSupport);
            if (typeArguments.notEmpty())
            {
                GenericTypeWithXArguments homogenizedTypeArgs = GenericType.resolveClassTypeParameterUsingInheritance(otherGenericType, genericType, processorSupport);
                ListIterable<? extends CoreInstance> typeParameters = genericTypeRawType.getValueForMetaPropertyToMany(M3Properties.typeParameters);
                for (int i = 0; i < typeArguments.size(); i++)
                {
                    CoreInstance typeParameter = typeParameters.get(i);
                    boolean isCovariant = TypeParameter.isCovariant(typeParameter);
                    String typeParameterName = PrimitiveUtilities.getStringValue(typeParameter.getValueForMetaPropertyToOne(M3Properties.name));
                    if (!GenericType.isGenericCompatibleWith(typeArguments.get(i), homogenizedTypeArgs.getArgumentByParameterName(typeParameterName), isCovariant, processorSupport))
                    {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    static CoreInstance getBestGenericTypeUsingContravariance(ListIterable<? extends CoreInstance> genericTypeSet, boolean replaceSourceInfo, SourceInformation newSourceInfo, ProcessorSupport processorSupport)
    {
        int genericTypeCount = genericTypeSet.size();
        if (genericTypeCount == 0)
        {
            // Empty set, so we return Any
            return Type.wrapGenericType(processorSupport.type_TopType(), replaceSourceInfo ? newSourceInfo : null, processorSupport);
        }
        if (genericTypeCount == 1)
        {
            // Only one generic type, so we return a copy of it
            return GenericType.copyGenericType(genericTypeSet.get(0), replaceSourceInfo, newSourceInfo, processorSupport);
        }

        CoreInstance topType = processorSupport.type_TopType();
        CoreInstance bottomType = processorSupport.type_BottomType();
        MutableList<CoreInstance> nonTopConcreteGenericTypeList = Lists.mutable.ofInitialCapacity(Math.min(genericTypeCount, 16));
        MutableList<CoreInstance> nonTopRawTypes = Lists.mutable.ofInitialCapacity(Math.min(genericTypeCount, 16));
        MutableSet<CoreInstance> nonTopConcreteGenericTypeSet = HashingStrategySets.mutable.ofInitialCapacity(new GenericTypeHashingStrategy(processorSupport), Math.min(genericTypeCount, 16));
        MutableMap<String, CoreInstance> nonConcreteGenericTypes = Maps.mutable.empty();
        for (CoreInstance genericType : genericTypeSet)
        {
            CoreInstance rawType = Instance.getValueForMetaPropertyToOneResolved(genericType, M3Properties.rawType, processorSupport);
            if (rawType == bottomType)
            {
                // Nil is present, so that's going to be the result
                return Type.wrapGenericType(rawType, replaceSourceInfo ? newSourceInfo : null, processorSupport);
            }

            if (rawType == null)
            {
                // Non-concrete type
                nonConcreteGenericTypes.getIfAbsentPut(GenericType.getTypeParameterName(genericType), genericType);
            }
            else if ((rawType != topType) && nonTopConcreteGenericTypeSet.add(genericType))
            {
                // Concrete non-top type
                nonTopConcreteGenericTypeList.add(genericType);
                nonTopRawTypes.add(rawType);
            }
        }

        int typeParameterCount = nonConcreteGenericTypes.size();
        int nonTopConcreteGenericTypeCount = nonTopConcreteGenericTypeList.size();

        if (nonTopConcreteGenericTypeCount == 0)
        {
            // All types are Any or non-concrete
            switch (typeParameterCount)
            {
                case 0:
                {
                    // No non-concrete types: all types are Any
                    return Type.wrapGenericType(topType, replaceSourceInfo ? newSourceInfo : null, processorSupport);
                }
                case 1:
                {
                    // Single type parameter
                    return GenericType.copyGenericType(nonConcreteGenericTypes.valuesView().getAny(), replaceSourceInfo, newSourceInfo, processorSupport);
                }
                default:
                {
                    // Multiple type parameters: return Nil
                    return Type.wrapGenericType(bottomType, replaceSourceInfo ? newSourceInfo : null, processorSupport);
                }
            }
        }

        // TODO if we have a mix of non-concrete and (non-Any) concrete generic types, we should probably return Nil; however, this breaks some tests
//        if (typeParameterCount > 0)
//        {
//            // We have a mix of non-concrete and (non-Any) concrete: return Nil
//            return Type.wrapGenericType(bottomType, replaceSourceInfo ? newSourceInfo : null, processorSupport);
//        }

        if (nonTopConcreteGenericTypeCount == 1)
        {
            // Only one concrete non-top type, so we return a copy of it
            return GenericType.copyGenericType(nonTopConcreteGenericTypeList.get(0), replaceSourceInfo, newSourceInfo, processorSupport);
        }

        // If one type is a subtype of all types, return that
        int subTypeOfAllIndex = nonTopRawTypes.detectIndex(type -> nonTopRawTypes.allSatisfy(other -> (type == other) || processorSupport.type_subTypeOf(type, other)));
        if (subTypeOfAllIndex != -1)
        {
            return GenericType.copyGenericType(nonTopConcreteGenericTypeList.get(subTypeOfAllIndex), replaceSourceInfo, newSourceInfo, processorSupport);
        }

        // Cannot find a common type, so we return Nil
        return Type.wrapGenericType(bottomType, replaceSourceInfo ? newSourceInfo : null, processorSupport);
    }

    static CoreInstance getBestGenericTypeUsingCovariance(ListIterable<? extends CoreInstance> genericTypeSet, CoreInstance knownMostGeneralGenericTypeBound, boolean replaceSourceInfo, SourceInformation newSourceInfo, ProcessorSupport processorSupport)
    {
        int genericTypeCount = genericTypeSet.size();
        if (genericTypeCount == 0)
        {
            // Empty set, so we return Nil
            return Type.wrapGenericType(processorSupport.type_BottomType(), replaceSourceInfo ? newSourceInfo : null, processorSupport);
        }
        if (genericTypeCount == 1)
        {
            // Only one generic type, so we return a copy of it
            return GenericType.copyGenericType(genericTypeSet.get(0), replaceSourceInfo, newSourceInfo, processorSupport);
        }

        CoreInstance topType = processorSupport.type_TopType();
        CoreInstance bottomType = processorSupport.type_BottomType();
        MutableList<CoreInstance> nonBottomConcreteGenericTypeList = Lists.mutable.ofInitialCapacity(Math.min(genericTypeCount, 16));
        MutableSet<CoreInstance> nonBottomConcreteGenericTypeSet = HashingStrategySets.mutable.ofInitialCapacity(new GenericTypeHashingStrategy(processorSupport), Math.min(genericTypeCount, 16));
        MutableMap<String, CoreInstance> nonConcreteGenericTypes = Maps.mutable.empty();
        for (CoreInstance genericType : genericTypeSet)
        {
            CoreInstance rawType = Instance.getValueForMetaPropertyToOneResolved(genericType, M3Properties.rawType, processorSupport);
            if (rawType == topType)
            {
                // Any is present, so that's going to be the result
                return Type.wrapGenericType(rawType, replaceSourceInfo ? newSourceInfo : null, processorSupport);
            }
            if ((knownMostGeneralGenericTypeBound != null) && GenericType.genericTypesEqual(genericType, knownMostGeneralGenericTypeBound, processorSupport))
            {
                return GenericType.copyGenericType(genericType, replaceSourceInfo, newSourceInfo, processorSupport);
            }

            if (rawType == null)
            {
                // Non-concrete type
                nonConcreteGenericTypes.getIfAbsentPut(GenericType.getTypeParameterName(genericType), genericType);
            }
            else if ((rawType != bottomType) && nonBottomConcreteGenericTypeSet.add(genericType))
            {
                // Non-Nil (possibly null) raw type
                nonBottomConcreteGenericTypeList.add(genericType);
            }
        }

        int typeParameterCount = nonConcreteGenericTypes.size();
        int nonBottomConcreteGenericTypesCount = nonBottomConcreteGenericTypeList.size();

        if (nonBottomConcreteGenericTypesCount == 0)
        {
            // All types are Nil or non-concrete
            switch (typeParameterCount)
            {
                case 0:
                {
                    // No non-concrete types: all types are Nil
                    return Type.wrapGenericType(bottomType, replaceSourceInfo ? newSourceInfo : null, processorSupport);
                }
                case 1:
                {
                    // Single type parameter
                    return GenericType.copyGenericType(nonConcreteGenericTypes.valuesView().getAny(), replaceSourceInfo, newSourceInfo, processorSupport);
                }
                default:
                {
                    // Multiple type parameters: return Any
                    return Type.wrapGenericType(topType, replaceSourceInfo ? newSourceInfo : null, processorSupport);
                }
            }
        }

        // TODO if we have a mix of non-concrete and (non-Nil) concrete generic types, we should probably return Any; however, this breaks some tests
//        if (typeParameterCount > 0)
//        {
//            // We have a mix of non-concrete and (non-Nil) concrete: return Any
//            return Type.wrapGenericType(topType, replaceSourceInfo ? newSourceInfo : null, processorSupport);
//        }

        if (nonBottomConcreteGenericTypesCount == 1)
        {
            // Only one concrete type, so we return a copy of it
            return GenericType.copyGenericType(nonBottomConcreteGenericTypeList.get(0), replaceSourceInfo, newSourceInfo, processorSupport);
        }

        // General case
        MutableList<ListIterable<CoreInstance>> generalizations = nonBottomConcreteGenericTypeList.collect(gt -> GenericType.getAllSuperTypesIncludingSelf(gt, processorSupport));

        int shortestLength = generalizations.get(0).size();
        int shortestIndex = 0;
        for (int i = 1; i < nonBottomConcreteGenericTypesCount; i++)
        {
            int length = generalizations.get(i).size();
            if (length < shortestLength)
            {
                shortestLength = length;
                shortestIndex = i;
            }
        }

        CoreInstance commonRawType = null;
        MutableList<CoreInstance> genericTypesAtSameLevel = Lists.mutable.ofInitialCapacity(nonBottomConcreteGenericTypesCount);
        ListIterable<CoreInstance> shortestGeneralizations = generalizations.remove(shortestIndex);

        // Special handling for FunctionTypes
        if (FunctionType.isFunctionType(Instance.getValueForMetaPropertyToOneResolved(shortestGeneralizations.get(0), M3Properties.rawType, processorSupport), processorSupport))
        {
            MutableList<CoreInstance> functionTypes = Lists.mutable.withAll(nonBottomConcreteGenericTypeList).with(shortestGeneralizations.get(0));
            for (ListIterable<CoreInstance> genls : generalizations)
            {
                if (!FunctionType.isFunctionType(Instance.getValueForMetaPropertyToOneResolved(genls.get(0), M3Properties.rawType, processorSupport), processorSupport))
                {
                    // Any is the only thing in common between FunctionTypes and non-FunctionTypes
                    return Type.wrapGenericType(topType, replaceSourceInfo ? newSourceInfo : null, processorSupport);
                }
                functionTypes.add(genls.get(0));
            }
            return GenericType.findBestCommonGenericType(functionTypes, true, true, replaceSourceInfo, newSourceInfo, processorSupport);
        }
        for (CoreInstance genericType : shortestGeneralizations)
        {
            genericTypesAtSameLevel.add(genericType);
            CoreInstance rawType = Instance.getValueForMetaPropertyToOneResolved(genericType, M3Properties.rawType, processorSupport);
            for (ListIterable<CoreInstance> genls : generalizations)
            {
                boolean present = false;
                for (CoreInstance general : genls)
                {
                    if (rawType == Instance.getValueForMetaPropertyToOneResolved(general, M3Properties.rawType, processorSupport) ||
                            (_RelationType.isRelationType(rawType, processorSupport) && _RelationType.equalRelationType(rawType, Instance.getValueForMetaPropertyToOneResolved(general, M3Properties.rawType, processorSupport), processorSupport)))
                    {
                        genericTypesAtSameLevel.add(general);
                        present = true;
                        break;
                    }
                }
                if (!present)
                {
                    genericTypesAtSameLevel.clear();
                    break;
                }
            }
            if (genericTypesAtSameLevel.notEmpty())
            {
                commonRawType = rawType;
                break;
            }
        }
        if (commonRawType == null)
        {
            // If we can't figure out anything better, we return Any
            return Type.wrapGenericType(topType, replaceSourceInfo ? newSourceInfo : null, processorSupport);
        }

        // We now have the generic types at the same raw type level
        CoreInstance resultGenericType = Type.wrapGenericType(commonRawType, replaceSourceInfo ? newSourceInfo : null, processorSupport);
        ListIterable<? extends CoreInstance> typeParameters = commonRawType.getValueForMetaPropertyToMany(M3Properties.typeParameters);
        if (typeParameters.notEmpty())
        {
            MutableList<CoreInstance> newTypeArguments = Lists.mutable.ofInitialCapacity(typeParameters.size());

            MutableList<ListIterable<? extends CoreInstance>> typeArguments = genericTypesAtSameLevel.collect(gt -> gt.getValueForMetaPropertyToMany(M3Properties.typeArguments));
            typeParameters.forEachWithIndex((typeParameter, i) ->
            {
                boolean covariant = TypeParameter.isCovariant(typeParameter);
                MutableList<CoreInstance> parameterTypeArguments = typeArguments.collect(args -> args.get(i));
                CoreInstance typeArgument = covariant ? getBestGenericTypeUsingCovariance(parameterTypeArguments, null, replaceSourceInfo, newSourceInfo, processorSupport) : getBestGenericTypeUsingContravariance(parameterTypeArguments, replaceSourceInfo, newSourceInfo, processorSupport);
                newTypeArguments.add(typeArgument);
            });

            Instance.setValuesForProperty(resultGenericType, M3Properties.typeArguments, newTypeArguments, processorSupport);
        }
        ListIterable<? extends CoreInstance> multiplicityParameters = commonRawType.getValueForMetaPropertyToMany(M3Properties.multiplicityParameters);
        if (multiplicityParameters.notEmpty())
        {
            MutableList<CoreInstance> newMultiplicityArguments = Lists.mutable.ofInitialCapacity(multiplicityParameters.size());

            MutableList<ListIterable<? extends CoreInstance>> multiplicityArguments = genericTypesAtSameLevel.collect(gt -> gt.getValueForMetaPropertyToMany(M3Properties.multiplicityArguments));
            multiplicityParameters.forEachWithIndex((multParameter, i) ->
            {
                MutableList<CoreInstance> multiplicities = multiplicityArguments.collect(args -> args.get(i));
                newMultiplicityArguments.add(multiplicities.contains(null) ? null : Multiplicity.minSubsumingMultiplicity(multiplicities, processorSupport));
            });

            Instance.setValuesForProperty(resultGenericType, M3Properties.multiplicityArguments, newMultiplicityArguments, processorSupport);
        }

        return resultGenericType;
    }

    static int findFunctionParametersCount(ListIterable<CoreInstance> genericTypeSet, ProcessorSupport processorSupport)
    {
        int size = -1;
        if (genericTypeSet.notEmpty())
        {
            CoreInstance topType = processorSupport.type_TopType();
            CoreInstance bottomType = processorSupport.type_BottomType();
            for (CoreInstance functionTypeGenericType : genericTypeSet)
            {
                // Validate multiplicity
                CoreInstance rawType = Instance.getValueForMetaPropertyToOneResolved(functionTypeGenericType, M3Properties.rawType, processorSupport);
                if (rawType == topType)
                {
                    return -1;
                }
                if (rawType != bottomType)
                {
                    int newSize = rawType.getValueForMetaPropertyToMany(M3Properties.parameters).size();
                    if (size == -1)
                    {
                        size = newSize;
                    }
                    else if (newSize != size)
                    {
                        return -1;
                    }
                }
            }
        }
        return size;
    }

    private static class GenericTypeHashingStrategy implements HashingStrategy<CoreInstance>
    {
        private final ProcessorSupport processorSupport;

        private GenericTypeHashingStrategy(ProcessorSupport processorSupport)
        {
            this.processorSupport = processorSupport;
        }

        @Override
        public int computeHashCode(CoreInstance genericType)
        {
            CoreInstance rawType = Instance.getValueForMetaPropertyToOneResolved(genericType, M3Properties.rawType, this.processorSupport);
            if (rawType == null)
            {
                return 11 + Objects.hashCode(GenericType.getTypeParameterName(genericType));
            }
            if (FunctionType.isFunctionType(rawType, this.processorSupport))
            {
                int hashCode = 17;
                for (CoreInstance parameter : rawType.getValueForMetaPropertyToMany(M3Properties.parameters))
                {
                    hashCode *= 31;
                    if (parameter != null)
                    {
                        CoreInstance parameterGT = parameter.getValueForMetaPropertyToOne(M3Properties.genericType);
                        if (parameterGT != null)
                        {
                            hashCode += computeHashCode(parameterGT);
                        }
                    }
                }
                hashCode *= 31;
                CoreInstance returnType = rawType.getValueForMetaPropertyToOne(M3Properties.returnType);
                if (returnType != null)
                {
                    CoreInstance returnGT = returnType.getValueForMetaPropertyToOne(M3Properties.genericType);
                    if (returnGT != null)
                    {
                        hashCode += computeHashCode(returnGT);
                    }
                }
                return hashCode;
            }
            if (_RelationType.isRelationType(rawType, this.processorSupport))
            {
                // Relation types are equal if their columns are, so the hash code must not depend on their identities.
                // The names of the columns are enough to tell most relation types apart.
                int hashCode = 23;
                for (CoreInstance column : rawType.getValueForMetaPropertyToMany(M3Properties.columns))
                {
                    hashCode = (31 * hashCode) + Objects.hashCode(PrimitiveUtilities.getStringValue(column.getValueForMetaPropertyToOne(M3Properties.name), null));
                }
                return hashCode;
            }
            return 19 + rawType.hashCode();
        }

        @Override
        public boolean equals(CoreInstance genericType1, CoreInstance genericType2)
        {
            return GenericType.genericTypesEqual(genericType1, genericType2, this.processorSupport);
        }
    }
}
