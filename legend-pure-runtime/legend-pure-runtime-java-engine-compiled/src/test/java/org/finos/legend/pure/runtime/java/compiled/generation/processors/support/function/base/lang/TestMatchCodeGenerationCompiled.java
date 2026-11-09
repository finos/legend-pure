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

package org.finos.legend.pure.runtime.java.compiled.generation.processors.support.function.base.lang;

import org.eclipse.collections.api.RichIterable;
import org.eclipse.collections.api.factory.Lists;
import org.finos.legend.pure.m3.coreinstance.meta.pure.metamodel.valuespecification.InstanceValue;
import org.finos.legend.pure.m3.execution.FunctionExecution;
import org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiled;
import org.finos.legend.pure.m4.coreinstance.CoreInstance;
import org.finos.legend.pure.runtime.java.compiled.compiler.StringJavaSource;
import org.finos.legend.pure.runtime.java.compiled.execution.FunctionExecutionCompiledBuilder;
import org.finos.legend.pure.runtime.java.compiled.factory.JavaModelFactoryRegistryLoader;
import org.finos.legend.pure.runtime.java.compiled.statelistener.JavaCompilerEventObserver;
import org.junit.After;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Generated Java for {@code match}: one anonymous class per match expression (the branches are methods of it), and
 * the same results as before for captured variables, multi-statement branches, nested matches, to-many results and
 * {@code match} with an extra parameter.
 */
public class TestMatchCodeGenerationCompiled extends AbstractPureTestWithCoreCompiled
{
    private static final List<StringJavaSource> CAPTURED_SOURCES = new ArrayList<>();

    private static final JavaCompilerEventObserver CAPTURING_OBSERVER = new JavaCompilerEventObserver()
    {
        @Override
        public void startGeneratingJavaFiles(String compileGroup)
        {
        }

        @Override
        public void endGeneratingJavaFiles(String compileGroup, RichIterable<StringJavaSource> sources)
        {
            sources.forEach(CAPTURED_SOURCES::add);
        }

        @Override
        public void startCompilingJavaFiles(String compileGroup)
        {
        }

        @Override
        public void endCompilingJavaFiles(String compileGroup)
        {
        }
    };

    private static final String SOURCE = "import test::matchgen::*;\n" +
            "Class test::matchgen::MatchGenCircle\n" +
            "{\n" +
            "    r : Integer[1];\n" +
            "}\n" +
            "Class test::matchgen::MatchGenSquare\n" +
            "{\n" +
            "    s : Integer[1];\n" +
            "}\n" +
            "Enum test::matchgen::MatchGenColour\n" +
            "{\n" +
            "    RED, GREEN\n" +
            "}\n" +
            "function test::matchgen::describe(x:Any[*], prefix:String[1]):String[1]\n" +
            "{\n" +
            "    let suffix = '!';\n" +
            "    $x->match([\n" +
            "        c:MatchGenCircle[1] | $prefix + 'circle ' + $c.r->toString() + $suffix,\n" +
            "        q:MatchGenSquare[1] | let n = $q.s * 2;\n" +
            "                              $prefix + 'square ' + $n->toString();,\n" +
            "        e:MatchGenColour[1] | $e->match([r:MatchGenColour[1] | if($r == MatchGenColour.RED, |'red', |'not red') + $suffix]),\n" +
            "        i:Integer[*] | $prefix + 'ints ' + $i->size()->toString(),\n" +
            "        a:Any[*] | 'other'\n" +
            "    ]);\n" +
            "}\n" +
            "function test::matchgen::exclaim(x:Any[*]):String[*]\n" +
            "{\n" +
            "    $x->match([s:String[*] | $s->map(v | $v + '?'), a:Any[*] | []]);\n" +
            "}\n" +
            "function test::matchgen::addWith(x:Any[1], extra:Integer[1]):String[1]\n" +
            "{\n" +
            "    $x->match([{i:Integer[1], e:Integer[1] | ($i + $e)->toString()}, {a:Any[1], e:Integer[1] | 'other ' + $e->toString()}], $extra);\n" +
            "}\n" +
            "function test::matchgen::run():Any[*]\n" +
            "{\n" +
            "    [\n" +
            "        describe(^MatchGenCircle(r=3), '> '),\n" +
            "        describe(^MatchGenSquare(s=4), '> '),\n" +
            "        describe(MatchGenColour.RED, '> '),\n" +
            "        describe(MatchGenColour.GREEN, '> '),\n" +
            "        describe([1, 2, 3], '> '),\n" +
            "        describe('x', '> '),\n" +
            "        exclaim(['a', 'b'])->joinStrings(','),\n" +
            "        exclaim(1)->size()->toString(),\n" +
            "        addWith(5, 10),\n" +
            "        addWith('x', 10)\n" +
            "    ];\n" +
            "}\n";

    @BeforeClass
    public static void setUp()
    {
        setUpRuntime(getFunctionExecution(), JavaModelFactoryRegistryLoader.loader());
    }

    @After
    public void cleanRuntime()
    {
        runtime.delete("fromString.pure");
        runtime.compile();
    }

    public static FunctionExecution getFunctionExecution()
    {
        return new FunctionExecutionCompiledBuilder().withJavaCompilerEventObserver(CAPTURING_OBSERVER).build();
    }

    @Test
    public void testMatchResults()
    {
        compileTestSource("fromString.pure", SOURCE);
        CoreInstance run = runtime.getFunction("test::matchgen::run():Any[*]");
        Assert.assertNotNull(run);
        CoreInstance result = functionExecution.start(run, Lists.immutable.empty());
        Assert.assertEquals(
                Lists.mutable.with(
                        "> circle 3!",
                        "> square 8",
                        "red!",
                        "not red!",
                        "> ints 3",
                        "other",
                        "a?,b?",
                        "0",
                        "15",
                        "other 10"),
                ((InstanceValue) result)._values().toList());
    }

    @Test
    public void testOneAnonymousClassPerMatch()
    {
        CAPTURED_SOURCES.clear();
        compileTestSource("fromString.pure", SOURCE);
        String code = CAPTURED_SOURCES.stream()
                .map(StringJavaSource::getCode)
                .filter(c -> c.contains("Root_test_matchgen_describe_Any_MANY__String_1__String_1_"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no generated source for test::matchgen"));
        // branches are methods of the per-match class, not anonymous classes of their own
        Assert.assertFalse(code, code.contains("new DefendedFunction()"));
        Assert.assertFalse(code, code.contains("new DefendedFunction2<"));
        // describe (outer + nested), exclaim and addWith: four match expressions, four anonymous classes
        Assert.assertEquals(code, 4, count(code, "new Object()"));
    }

    private static int count(String text, String token)
    {
        int n = 0;
        for (int i = text.indexOf(token); i >= 0; i = text.indexOf(token, i + token.length()))
        {
            n++;
        }
        return n;
    }
}
