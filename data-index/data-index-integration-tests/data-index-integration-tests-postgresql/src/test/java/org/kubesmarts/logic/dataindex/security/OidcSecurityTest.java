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

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.oidc.server.OidcWiremockTestResource;
import io.smallrye.jwt.build.Jwt;
import io.smallrye.jwt.build.JwtClaimsBuilder;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;

@QuarkusTest
@TestProfile(OidcSecurityTest.Profile.class)
@QuarkusTestResource(OidcWiremockTestResource.class)
class OidcSecurityTest extends SecuredGraphQLTestBase {

    public static class Profile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "logic.apps.data-index.security.type", "OIDC",
                    "quarkus.oidc.tenant-enabled", "true",
                    "quarkus.oidc.auth-server-url", "${keycloak.url}/realms/quarkus/",
                    "smallrye.jwt.sign.key.location", "privateKey.jwk");
        }
    }

    @Test
    void missingOrInvalidTokenReturns401() {
        query(null, WORKFLOWS).statusCode(401);
        query("not-a-jwt", WORKFLOWS).statusCode(401);
        query(token(Set.of("flow-invoker")).issuer("https://other.example.com").sign(), WORKFLOWS).statusCode(401);
    }

    @Test
    void tokenWithoutAcceptedRoleReturns403() {
        query(token(Set.of("user")).claim("namespace", "team-a").sign(), WORKFLOWS).statusCode(403);
    }

    @Test
    void scopedTokenReadsOnlyItsNamespace() {
        String jwt = token(Set.of("flow-invoker")).claim("namespace", "team-a").sign();
        query(jwt, WORKFLOWS).statusCode(200).body("data.getWorkflowInstances.id", contains(WF_A));
        query(jwt, WORKFLOWS_FILTERED).statusCode(200).body("data.getWorkflowInstances.id", contains(WF_A));
        query(jwt, TASKS_PAGED).statusCode(200).body("data.getTaskExecutions.id", contains(TASK_A));
        query(jwt, workflow(WF_B)).statusCode(200).body("data.getWorkflowInstance", nullValue());
        query(jwt, task(TASK_UNKNOWN)).statusCode(200).body("data.getTaskExecution", nullValue());
        query(jwt, tasksOf(WF_B)).statusCode(200).body("data.getTaskExecutionsByWorkflowInstance", empty());
    }

    @Test
    void arrayAndCommaSeparatedClaims() {
        query(token(Set.of("flow-invoker")).claim("namespace", List.of("team-a", "team-b")).sign(), TASKS).statusCode(200)
                .body("data.getTaskExecutions.id", containsInAnyOrder(TASK_A, TASK_B));
        query(token(Set.of("flow-invoker")).claim("namespace", "team-a, team-b").sign(), TASKS).statusCode(200)
                .body("data.getTaskExecutions.id", containsInAnyOrder(TASK_A, TASK_B));
    }

    @Test
    void invokerWithoutNamespaceClaimReadsNothing() {
        String jwt = token(Set.of("flow-invoker")).sign();
        query(jwt, WORKFLOWS).statusCode(200).body("data.getWorkflowInstances", empty());
        query(jwt, TASKS).statusCode(200).body("data.getTaskExecutions", empty());
        query(jwt, workflow(WF_A)).statusCode(200).body("data.getWorkflowInstance", nullValue());
        query(token(Set.of("flow-invoker")).claim("namespace", " ").sign(), WORKFLOWS).statusCode(200)
                .body("data.getWorkflowInstances", empty());
    }

    @Test
    void adminWithoutNamespaceClaimReadsEverything() {
        query(token(Set.of("flow-admin")).sign(), WORKFLOWS).statusCode(200)
                .body("data.getWorkflowInstances.id", containsInAnyOrder(WF_A, WF_B, WF_UNKNOWN));
    }

    @Test
    void wildcardClaimReadsEverything() {
        query(token(Set.of("flow-invoker")).claim("namespace", "*").sign(), TASKS).statusCode(200)
                .body("data.getTaskExecutions.id", containsInAnyOrder(TASK_A, TASK_B, TASK_UNKNOWN));
    }

    private static JwtClaimsBuilder token(Set<String> roles) {
        return Jwt.preferredUserName("alice").groups(roles).issuer("https://server.example.com")
                .audience("https://service.example.com");
    }
}
