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
package org.apache.maven.buildcache.its;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

import org.apache.maven.buildcache.its.junit.IntegrationTest;
import org.apache.maven.it.VerificationException;
import org.apache.maven.it.Verifier;
import org.junit.jupiter.api.Test;

/**
 * A module restored from a cache entry of a build that ended before package (its main artifact is the compile output
 * directory) must be resolved by downstream modules of the same reactor from its restored classes, not from an older
 * artifact in the local repository.
 */
@IntegrationTest("src/test/projects/directory-restore-reactor")
class DirectoryRestoreReactorTest {

    private static final String API = "api/src/main/java/org/apache/maven/caching/test/reactor/api/Api.java";
    private static final String CONSUMER =
            "consumer/src/main/java/org/apache/maven/caching/test/reactor/consumer/Consumer.java";

    @Test
    void downstreamModuleUsesRestoredClassesInsteadOfLocalRepositoryArtifact(Verifier verifier)
            throws VerificationException, IOException {
        verifier.setAutoclean(false);

        // The local repository holds an API without added().
        verifier.setLogFileName("../log-install.txt");
        verifier.executeGoals(Arrays.asList("clean", "install"));
        verifier.verifyErrorFreeLog();

        // A compile-only build adds and uses added(); it saves the API's compile output directory to the cache.
        replace(
                verifier,
                API,
                "    public static String value() {",
                "    public static String added() {\n        return \"added\";\n    }\n\n    public static String value() {");
        replace(verifier, CONSUMER, "return Api.value();", "return Api.value() + Api.added();");
        verifier.setLogFileName("../log-compile.txt");
        verifier.executeGoal("compile");
        verifier.verifyErrorFreeLog();

        // Only the consumer changes: the API is restored from that entry, and the consumer must compile against it.
        replace(verifier, CONSUMER, "return Api.value() + Api.added();", "return Api.added() + Api.value();");
        verifier.setLogFileName("../log-compile-restored.txt");
        verifier.executeGoal("compile");
        verifier.verifyTextInLog(
                "Found cached build, restoring org.apache.maven.caching.test.reactor:directory-restore-api");
        verifier.verifyErrorFreeLog();
        verifier.verifyFilePresent(
                "consumer/target/classes/org/apache/maven/caching/test/reactor/consumer/Consumer.class");
    }

    private static void replace(Verifier verifier, String file, String before, String after) throws IOException {
        Path path = Paths.get(verifier.getBasedir(), file);
        String text = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        if (!text.contains(before)) {
            throw new IllegalStateException(file + " does not contain " + before);
        }
        Files.write(path, text.replace(before, after).getBytes(StandardCharsets.UTF_8));
    }
}
