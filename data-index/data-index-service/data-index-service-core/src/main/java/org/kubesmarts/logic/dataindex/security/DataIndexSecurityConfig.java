/*
 * Copyright 2026 KubeSmarts Authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.kubesmarts.logic.dataindex.security;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

@ConfigMapping(prefix = "logic.apps.data-index.security")
public interface DataIndexSecurityConfig {

    enum Type {
        NONE,
        API_KEY,
        OIDC
    }

    @WithDefault("NONE")
    Type type();

    Namespace namespace();

    Map<String, ApiKey> apiKeys();

    interface Namespace {

        /** JWT claim holding the namespace grants in OIDC mode. */
        @WithDefault("namespace")
        String claim();

        @WithDefault("true")
        boolean validate();
    }

    interface ApiKey {

        String secret();

        Set<String> roles();

        /** Omitted grants all namespaces, as in the Quarkus Flow runner. */
        Optional<Set<String>> namespaces();
    }
}
