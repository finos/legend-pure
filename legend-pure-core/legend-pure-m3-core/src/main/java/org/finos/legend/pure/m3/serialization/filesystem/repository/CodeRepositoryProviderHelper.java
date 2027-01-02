// Copyright 2021 Goldman Sachs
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

package org.finos.legend.pure.m3.serialization.filesystem.repository;

import org.eclipse.collections.api.RichIterable;
import org.eclipse.collections.api.block.predicate.Predicate;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Sets;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.set.MutableSet;
import org.eclipse.collections.impl.utility.Iterate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.CodeSource;
import java.util.ServiceLoader;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class CodeRepositoryProviderHelper
{
    public static Predicate<String> notPlatformAndCoreString = c -> !c.startsWith("platform") && !c.startsWith("core");
    public static Predicate<CodeRepository> notPlatformAndCore = c -> notPlatformAndCoreString.accept(c.getName());
    public static Predicate<String> platformAndCoreString = c -> c.startsWith("platform") || c.startsWith("core");
    public static Predicate<CodeRepository> platformAndCore = c -> platformAndCoreString.accept(c.getName());

    public static RichIterable<CodeRepository> findCodeRepositories(Path directory)
    {
        try (Stream<Path> stream = Files.walk(directory, 1))
        {
            return stream.filter(p -> p.toString().endsWith("definition.json"))
                    .map(GenericCodeRepository::build)
                    .collect(Collectors.toCollection(Lists.mutable::empty));
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }

    public static RichIterable<CodeRepository> allCodeRepositories(Path directory)
    {
        return Lists.mutable.withAll(findCodeRepositories()).withAll(findCodeRepositories(directory));
    }

    /**
     * Find platform code repository accessible via a {@linkplain CodeRepositoryProvider}.
     *
     * @return platform code repositories
     */
    public static CodeRepository findPlatformCodeRepository()
    {
        return findCodeRepositories(false).detect(c -> "platform".equals(c.getName()));
    }

    /**
     * Find all code repositories accessible via a {@linkplain CodeRepositoryProvider}.
     *
     * @return all code repositories
     */
    public static RichIterable<CodeRepository> findCodeRepositories()
    {
        return findCodeRepositories(false);
    }

    /**
     * Find all code repositories accessible via a {@linkplain CodeRepositoryProvider}. If refresh is true, then any
     * provider caches will be cleared.
     *
     * @param refresh whether to refresh caches
     * @return all code repositories
     */
    public static RichIterable<CodeRepository> findCodeRepositories(boolean refresh)
    {
        return getRepositories(ServiceLoader.load(CodeRepositoryProvider.class), refresh);
    }

    /**
     * Find all code repositories accessible via a {@linkplain CodeRepositoryProvider} in the given class loader.
     *
     * @param classLoader class loader
     * @return all code repositories
     */
    public static RichIterable<CodeRepository> findCodeRepositories(ClassLoader classLoader)
    {
        return findCodeRepositories(classLoader, false);
    }

    /**
     * Find all code repositories accessible via a {@linkplain CodeRepositoryProvider} in the given class loader. If
     * refresh is true, then any provider caches will be cleared.
     *
     * @param classLoader class loader
     * @param refresh     whether to refresh caches
     * @return all code repositories
     */
    public static RichIterable<CodeRepository> findCodeRepositories(ClassLoader classLoader, boolean refresh)
    {
        return getRepositories(ServiceLoader.load(CodeRepositoryProvider.class, classLoader), refresh);
    }

    /**
     * <p>Find all code repositories accessible via a {@linkplain CodeRepositoryProvider} in the given class loader, and
     * add the given extra repositories to them. Provider caches will be cleared.</p>
     *
     * <p>The output directory of the module being built may still hold the results of an earlier build, in which case
     * the module's own repositories are found in the class loader as well as being given as extra repositories. So a
     * repository whose provider was loaded from {@code moduleOutputDirectory} is replaced by the extra repository with
     * the same name. A repository from anywhere else is never replaced: if it has the same name as an extra repository,
     * both are in the result, and it is for the caller to reject them (as {@link CodeRepositorySet.Builder} does).</p>
     *
     * @param classLoader           class loader
     * @param extraRepositories     extra repositories
     * @param moduleOutputDirectory output directory of the module being built; may be null, and need not exist
     * @return all code repositories in the class loader plus the extra repositories
     */
    public static RichIterable<CodeRepository> findCodeRepositories(ClassLoader classLoader, Iterable<? extends CodeRepository> extraRepositories, Path moduleOutputDirectory)
    {
        MutableSet<String> extraNames = Iterate.collect(extraRepositories, CodeRepository::getName, Sets.mutable.empty());
        MutableList<CodeRepository> repositories = Lists.mutable.empty();
        ServiceLoader<CodeRepositoryProvider> serviceLoader = ServiceLoader.load(CodeRepositoryProvider.class, classLoader);
        serviceLoader.reload();
        serviceLoader.forEach(provider ->
        {
            RichIterable<CodeRepository> provided = provider.repositories();
            boolean replaceable = provided.anySatisfy(r -> extraNames.contains(r.getName())) && isLoadedFrom(provider.getClass(), moduleOutputDirectory);
            repositories.addAllIterable(replaceable ? provided.reject(r -> extraNames.contains(r.getName())) : provided);
        });
        return repositories.withAll(extraRepositories);
    }

    private static boolean isLoadedFrom(Class<?> cls, Path directory)
    {
        CodeSource codeSource = cls.getProtectionDomain().getCodeSource();
        URL location = (codeSource == null) ? null : codeSource.getLocation();
        if ((directory == null) || (location == null) || !"file".equals(location.getProtocol()) || !Files.isDirectory(directory))
        {
            return false;
        }
        try
        {
            return Files.isSameFile(Paths.get(location.toURI()), directory);
        }
        catch (URISyntaxException e)
        {
            throw new RuntimeException("Invalid location for " + cls.getName() + ": " + location, e);
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }

    private static RichIterable<CodeRepository> getRepositories(ServiceLoader<CodeRepositoryProvider> serviceLoader, boolean reload)
    {
        if (reload)
        {
            serviceLoader.reload();
        }
        return Iterate.flatCollect(serviceLoader, CodeRepositoryProvider::repositories, Lists.mutable.empty());
    }

    public static boolean isCoreRepository(CodeRepository codeRepository)
    {
        return codeRepository != null && codeRepository.getName() != null && codeRepository.getName().startsWith("core");
    }
}
