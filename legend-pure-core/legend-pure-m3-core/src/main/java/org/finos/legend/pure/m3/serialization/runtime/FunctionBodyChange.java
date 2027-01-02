// Copyright 2027 Goldman Sachs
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

package org.finos.legend.pure.m3.serialization.runtime;

import org.antlr.v4.runtime.ANTLRInputStream;
import org.antlr.v4.runtime.Token;
import org.eclipse.collections.api.RichIterable;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.map.MapIterable;
import org.eclipse.collections.api.map.MutableMap;
import org.eclipse.collections.api.set.MutableSet;
import org.eclipse.collections.api.stack.primitive.MutableIntStack;
import org.eclipse.collections.impl.factory.primitive.IntStacks;
import org.finos.legend.pure.m3.coreinstance.Package;
import org.finos.legend.pure.m3.coreinstance.meta.pure.metamodel.PackageableElement;
import org.finos.legend.pure.m3.coreinstance.meta.pure.metamodel.function.ConcreteFunctionDefinition;
import org.finos.legend.pure.m3.serialization.grammar.m3parser.antlr.M3Lexer;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.finos.legend.pure.m4.coreinstance.SourceInformation;

/**
 * A function in a modified source where only the body is different. The function which was there before is kept and is
 * given the new body, so that what uses the function does not need to be compiled again.
 */
class FunctionBodyChange
{
    private final ConcreteFunctionDefinition<?> function;
    private final ConcreteFunctionDefinition<?> newlyParsed;
    private final MapIterable<CoreInstance, SourceInformation> oldSourceInfo;

    private FunctionBodyChange(ConcreteFunctionDefinition<?> function, ConcreteFunctionDefinition<?> newlyParsed, MapIterable<CoreInstance, SourceInformation> oldSourceInfo)
    {
        this.function = function;
        this.newlyParsed = newlyParsed;
        this.oldSourceInfo = oldSourceInfo;
    }

    /**
     * The function from the old state of the source, which is to be kept.
     */
    ConcreteFunctionDefinition<?> getFunction()
    {
        return this.function;
    }

    /**
     * The function created by parsing the new content, which is to be discarded once its body has been taken.
     */
    ConcreteFunctionDefinition<?> getNewlyParsed()
    {
        return this.newlyParsed;
    }

    /**
     * Put the old function back in its package in place of the newly parsed one.
     */
    void restoreToPackage()
    {
        Package pkg = this.newlyParsed._package();
        pkg._childrenRemove(this.newlyParsed);
        pkg._childrenAdd(this.function);
        this.function._package(pkg);
    }

    /**
     * Give the old function the new body. The old body must have been unbound.
     */
    void replaceBody()
    {
        SourceInformation newSourceInfo = this.newlyParsed.getSourceInformation();
        int offset = newSourceInfo.getStartLine() - this.oldSourceInfo.get(this.function).getStartLine();
        this.oldSourceInfo.forEachKeyValue((instance, sourceInfo) -> instance.setSourceInformation(new SourceInformation(sourceInfo.getSourceId(), sourceInfo.getStartLine() + offset, sourceInfo.getStartColumn(), sourceInfo.getLine() + offset, sourceInfo.getColumn(), sourceInfo.getEndLine() + offset, sourceInfo.getEndColumn())));
        this.function.setSourceInformation(newSourceInfo);
        this.function._expressionSequence(this.newlyParsed._expressionSequence());
    }

    /**
     * Find the functions in a newly parsed source where only the body is different.
     *
     * @param source       source, which has been parsed
     * @param oldState     state of the source before it was modified
     * @param importGroups current import groups of the source
     * @return functions where only the body is different
     */
    static ListIterable<FunctionBodyChange> find(Source source, SourceState oldState, RichIterable<? extends PackageableElement> importGroups)
    {
        MutableSet<CoreInstance> newInstances = source.getNewInstances().toSet();
        MutableList<ConcreteFunctionDefinition<?>> oldFunctions = selectFunctions(oldState.getInstances().reject(newInstances::contains));
        MutableList<ConcreteFunctionDefinition<?>> newFunctions = selectFunctions(source.getNewInstances().reject(oldState.getInstances()::contains));
        if (oldFunctions.isEmpty() || newFunctions.isEmpty())
        {
            return Lists.immutable.empty();
        }

        // The parser keeps an import group only if its imports are the same
        MutableMap<String, PackageableElement> unchangedImportGroups = Maps.mutable.empty();
        importGroups.forEach(ig ->
        {
            if (oldState.getImportGroups().anySatisfy(old -> old == ig))
            {
                unchangedImportGroups.put(ig._name(), ig);
            }
        });

        MutableMap<String, MutableList<ConcreteFunctionDefinition<?>>> oldByHeader = Maps.mutable.empty();
        oldFunctions.forEach(f -> addByHeader(f, oldState.instanceImportGroupInSource(f), oldState.instanceContentInSource(f), unchangedImportGroups, oldByHeader));
        if (oldByHeader.isEmpty())
        {
            return Lists.immutable.empty();
        }

        String[] contentLines = source.getContent().split("\\R");
        MutableMap<String, MutableList<ConcreteFunctionDefinition<?>>> newByHeader = Maps.mutable.empty();
        newFunctions.forEach(f -> addByHeader(f, SourceState.getInstanceImportId(f, importGroups), SourceState.getInstanceContent(f, contentLines), unchangedImportGroups, newByHeader));

        MutableList<FunctionBodyChange> changes = Lists.mutable.empty();
        oldByHeader.forEachKeyValue((header, oldWithHeader) ->
        {
            MutableList<ConcreteFunctionDefinition<?>> newWithHeader = newByHeader.get(header);
            if ((oldWithHeader.size() == 1) && (newWithHeader != null) && (newWithHeader.size() == 1))
            {
                ConcreteFunctionDefinition<?> oldFunction = oldWithHeader.get(0);
                MapIterable<CoreInstance, SourceInformation> oldSourceInfo = oldState.instanceSourceInformationInSource(oldFunction);
                if (oldSourceInfo.get(oldFunction).getStartColumn() == newWithHeader.get(0).getSourceInformation().getStartColumn())
                {
                    changes.add(new FunctionBodyChange(oldFunction, newWithHeader.get(0), oldSourceInfo));
                }
            }
        });
        return changes;
    }

    private static MutableList<ConcreteFunctionDefinition<?>> selectFunctions(RichIterable<? extends CoreInstance> instances)
    {
        MutableList<ConcreteFunctionDefinition<?>> functions = Lists.mutable.empty();
        instances.forEach(instance ->
        {
            if (instance instanceof ConcreteFunctionDefinition)
            {
                // Lambdas in constraints are numbered after those in the body, so the constraints cannot be kept when the body changes
                ConcreteFunctionDefinition<?> function = (ConcreteFunctionDefinition<?>) instance;
                if (function._preConstraints().isEmpty() && function._postConstraints().isEmpty())
                {
                    functions.add(function);
                }
            }
        });
        return functions;
    }

    private static void addByHeader(ConcreteFunctionDefinition<?> function, String importGroup, String content, MutableMap<String, PackageableElement> unchangedImportGroups, MutableMap<String, MutableList<ConcreteFunctionDefinition<?>>> functionsByHeader)
    {
        if ((importGroup != null) && unchangedImportGroups.containsKey(importGroup))
        {
            String header = getHeader(content);
            if (header != null)
            {
                functionsByHeader.getIfAbsentPut(importGroup + "\n" + header, Lists.mutable::empty).add(function);
            }
        }
    }

    /**
     * Get the text of a function before the bracket that opens its body, or null if that cannot be found.
     */
    static String getHeader(String functionText)
    {
        M3Lexer lexer = new M3Lexer(new ANTLRInputStream(functionText));
        lexer.removeErrorListeners();

        // The signature may also have brackets, so find the one matching the last
        MutableIntStack open = IntStacks.mutable.empty();
        int lastMatched = -1;
        int lastType = Token.EOF;
        for (Token token = lexer.nextToken(); token.getType() != Token.EOF; token = lexer.nextToken())
        {
            lastType = token.getType();
            if (lastType == M3Lexer.CURLY_BRACKET_OPEN)
            {
                open.push(token.getStartIndex());
            }
            else if (lastType == M3Lexer.CURLY_BRACKET_CLOSE)
            {
                if (open.isEmpty())
                {
                    return null;
                }
                lastMatched = open.pop();
            }
        }
        return ((lastType == M3Lexer.CURLY_BRACKET_CLOSE) && open.isEmpty()) ? functionText.substring(0, lastMatched) : null;
    }
}
