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

import org.junit.jupiter.api.Test;

import io.smallrye.config.EnvConfigSource;
import io.smallrye.config.SmallRyeConfig;
import io.smallrye.config.SmallRyeConfigBuilder;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * API keys are usually injected as environment variables from a Kubernetes Secret.
 */
class DataIndexSecurityConfigEnvTest {

    @Test
    void apiKeysFromEnvironmentVariables() {
        SmallRyeConfig config = new SmallRyeConfigBuilder()
                .withSources(new EnvConfigSource(Map.of(
                        "LOGIC_APPS_DATA_INDEX_SECURITY_TYPE", "API_KEY",
                        "LOGIC_APPS_DATA_INDEX_SECURITY_API_KEYS_CI_SECRET", "s3cret",
                        "LOGIC_APPS_DATA_INDEX_SECURITY_API_KEYS_CI_ROLES", "flow-invoker",
                        "LOGIC_APPS_DATA_INDEX_SECURITY_API_KEYS_CI_NAMESPACES", "team-a,team-b"), 300))
                .withMapping(DataIndexSecurityConfig.class)
                .build();

        DataIndexSecurityConfig security = config.getConfigMapping(DataIndexSecurityConfig.class);
        assertThat(security.type()).isEqualTo(DataIndexSecurityConfig.Type.API_KEY);
        assertThat(security.apiKeys()).containsOnlyKeys("ci");
        assertThat(security.apiKeys().get("ci").secret()).isEqualTo("s3cret");
        assertThat(security.apiKeys().get("ci").roles()).containsExactly("flow-invoker");
        assertThat(security.apiKeys().get("ci").namespaces()).hasValueSatisfying(ns -> assertThat(ns).containsExactlyInAnyOrder("team-a", "team-b"));
        assertThat(security.namespace().validate()).isTrue();
        assertThat(security.namespace().claim()).isEqualTo("namespace");
    }
}
