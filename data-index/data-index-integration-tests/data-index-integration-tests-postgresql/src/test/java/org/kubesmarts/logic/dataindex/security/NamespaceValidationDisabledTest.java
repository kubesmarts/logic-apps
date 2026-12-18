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

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;

import static org.hamcrest.Matchers.containsInAnyOrder;

@QuarkusTest
@TestProfile(NamespaceValidationDisabledTest.Profile.class)
class NamespaceValidationDisabledTest extends SecuredGraphQLTestBase {

    public static class Profile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            String p = "logic.apps.data-index.security.";
            return Map.of(
                    p + "type", "API_KEY",
                    p + "namespace.validate", "false",
                    p + "api-keys.team-a.secret", "team-a-secret",
                    p + "api-keys.team-a.roles", "flow-invoker",
                    p + "api-keys.team-a.namespaces", "team-a",
                    p + "api-keys.reader.secret", "reader-secret",
                    p + "api-keys.reader.roles", "flow-service-reader");
        }
    }

    @Test
    void namespacesAreNotChecked() {
        query("team-a-secret", WORKFLOWS).statusCode(200)
                .body("data.getWorkflowInstances.id", containsInAnyOrder(WF_A, WF_B, WF_UNKNOWN));
    }

    @Test
    void rolesAreStillRequired() {
        query("reader-secret", WORKFLOWS).statusCode(403);
        query(null, WORKFLOWS).statusCode(401);
    }
}
