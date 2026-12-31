/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.maven.plugins.jdeps;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

import org.apache.maven.artifact.DefaultArtifact;
import org.apache.maven.artifact.handler.DefaultArtifactHandler;
import org.apache.maven.project.MavenProject;
import org.apache.maven.toolchain.ToolchainManager;
import org.codehaus.plexus.util.cli.Commandline;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbstractJDepsMojoTest {

    private static class TestJDepsMojo extends AbstractJDepsMojo {
        TestJDepsMojo(ToolchainManager toolchainManager) {
            super(toolchainManager);
        }

        @Override
        protected String getClassesDirectory() {
            return "/path/to/classes";
        }

        @Override
        protected Collection<Path> getClassPath() {
            return new HashSet<>();
        }
    }

    @Test
    void filtersDependenciesByFullCoordinate() throws Exception {
        TestJDepsMojo mojo = new TestJDepsMojo(null);
        DefaultArtifact included = artifact("org.foo", "api");
        DefaultArtifact excluded = artifact("org.foo", "internal");
        DefaultArtifact other = artifact("com.example", "api");
        MavenProject project = new MavenProject();
        project.setArtifacts(new LinkedHashSet<>(Arrays.asList(included, excluded, other)));
        setField(mojo, "project", project);
        setField(mojo, "dependenciesToAnalyzeIncludes", Arrays.asList("org.foo:*"));
        setField(mojo, "dependenciesToAnalyzeExcludes", Arrays.asList("org.foo:internal"));

        Set<Path> paths = mojo.getDependenciesToAnalyze(false);
        assertTrue(paths.contains(included.getFile().toPath()));
        assertFalse(paths.contains(excluded.getFile().toPath()));
        assertFalse(paths.contains(other.getFile().toPath()));
    }

    private static DefaultArtifact artifact(String group, String name) {
        DefaultArtifact artifact =
                new DefaultArtifact(group, name, "1", "compile", "jar", null, new DefaultArtifactHandler("jar"));
        artifact.setFile(new java.io.File(group + "-" + name + ".jar"));
        return artifact;
    }

    private static void setField(TestJDepsMojo mojo, String name, Object value) throws Exception {
        Field field = AbstractJDepsMojo.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(mojo, value);
    }

    @Test
    void testJDKInternalsOptionIsAdded() throws Exception {
        TestJDepsMojo mojo = new TestJDepsMojo(null);

        // Set jdkinternals to true
        Field jdkInternalsField = AbstractJDepsMojo.class.getDeclaredField("jdkinternals");
        jdkInternalsField.setAccessible(true);
        jdkInternalsField.setBoolean(mojo, true);

        Commandline cmd = new Commandline();
        Set<Path> dependenciesToAnalyze = new HashSet<>();
        dependenciesToAnalyze.add(Paths.get("/path/to/classes"));

        mojo.addJDepsOptions(cmd, dependenciesToAnalyze);

        String cmdLine = cmd.toString();
        assertTrue(cmdLine.contains("-jdkinternals"), "Command line should contain -jdkinternals flag");
    }

    @Test
    void testJDKInternalsOptionNotAddedWhenFalse() throws Exception {
        TestJDepsMojo mojo = new TestJDepsMojo(null);

        // Set jdkinternals to false (default)
        Field jdkInternalsField = AbstractJDepsMojo.class.getDeclaredField("jdkinternals");
        jdkInternalsField.setAccessible(true);
        jdkInternalsField.setBoolean(mojo, false);

        Commandline cmd = new Commandline();
        Set<Path> dependenciesToAnalyze = new HashSet<>();
        dependenciesToAnalyze.add(Paths.get("/path/to/classes"));

        mojo.addJDepsOptions(cmd, dependenciesToAnalyze);

        String cmdLine = cmd.toString();
        assertFalse(
                cmdLine.contains("-jdkinternals"), "Command line should not contain -jdkinternals flag when disabled");
    }

    @Test
    void testMultiReleaseOptionIsAddedWhenExplicitlyConfigured() throws Exception {
        TestJDepsMojo mojo = new TestJDepsMojo(null);

        Field effectiveMultiReleaseField = AbstractJDepsMojo.class.getDeclaredField("effectiveMultiRelease");
        effectiveMultiReleaseField.setAccessible(true);
        effectiveMultiReleaseField.set(mojo, "base");

        Commandline cmd = new Commandline();
        Set<Path> dependenciesToAnalyze = new HashSet<>();
        dependenciesToAnalyze.add(Paths.get("/path/to/classes"));

        mojo.addJDepsOptions(cmd, dependenciesToAnalyze);

        String cmdLine = cmd.toString();
        assertTrue(cmdLine.contains("--multi-release"), "Command line should contain --multi-release flag");
        assertTrue(cmdLine.contains("base"), "Command line should contain the configured multi-release value");
    }

    @Test
    void testMultiReleaseOptionNotAddedByDefault() throws Exception {
        TestJDepsMojo mojo = new TestJDepsMojo(null);

        Commandline cmd = new Commandline();
        Set<Path> dependenciesToAnalyze = new HashSet<>();
        dependenciesToAnalyze.add(Paths.get("/path/to/classes"));

        mojo.addJDepsOptions(cmd, dependenciesToAnalyze);

        String cmdLine = cmd.toString();
        assertFalse(
                cmdLine.contains("--multi-release"),
                "Command line should not contain --multi-release flag unless resolved");
    }

    @Test
    void testFeatureVersionParsesCurrentScheme() {
        assertEquals(17, AbstractJDepsMojo.featureVersion("17.0.20.1"));
        assertEquals(9, AbstractJDepsMojo.featureVersion("9-ea"));
        assertEquals(21, AbstractJDepsMojo.featureVersion("21"));
    }

    @Test
    void testFeatureVersionParsesLegacyScheme() {
        assertEquals(8, AbstractJDepsMojo.featureVersion("1.8.0_292"));
    }

    @Test
    void testFeatureVersionReturnsNegativeOneOnGarbage() {
        assertEquals(-1, AbstractJDepsMojo.featureVersion(""));
        assertEquals(-1, AbstractJDepsMojo.featureVersion(null));
        assertEquals(-1, AbstractJDepsMojo.featureVersion("not a version"));
    }
}
