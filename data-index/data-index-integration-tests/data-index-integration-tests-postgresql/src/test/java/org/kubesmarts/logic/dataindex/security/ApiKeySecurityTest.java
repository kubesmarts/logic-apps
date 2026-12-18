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

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;

@QuarkusTest
@TestProfile(ApiKeySecurityTest.Profile.class)
class ApiKeySecurityTest extends SecuredGraphQLTestBase {

    public static class Profile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            String p = "logic.apps.data-index.security.";
            return Map.ofEntries(
                    Map.entry(p + "type", "API_KEY"),
                    Map.entry(p + "api-keys.admin.secret", "admin-secret"),
                    Map.entry(p + "api-keys.admin.roles", "flow-admin"),
                    Map.entry(p + "api-keys.team-a.secret", "team-a-secret"),
                    Map.entry(p + "api-keys.team-a.roles", "flow-invoker"),
                    Map.entry(p + "api-keys.team-a.namespaces", "team-a"),
                    Map.entry(p + "api-keys.all.secret", "all-secret"),
                    Map.entry(p + "api-keys.all.roles", "flow-invoker"),
                    Map.entry(p + "api-keys.wildcard.secret", "wildcard-secret"),
                    Map.entry(p + "api-keys.wildcard.roles", "flow-invoker"),
                    Map.entry(p + "api-keys.wildcard.namespaces", "*"),
                    Map.entry(p + "api-keys.reader.secret", "reader-secret"),
                    Map.entry(p + "api-keys.reader.roles", "flow-service-reader"));
        }
    }

    @Test
    void missingCredentialsReturn401() {
        query(null, WORKFLOWS).statusCode(401);
    }

    @Test
    void invalidKeyReturns401() {
        query("wrong-secret", WORKFLOWS).statusCode(401);
        given().header("Authorization", "Basic Zm9vOmJhcg==").body("{}").post("/graphql").then().statusCode(401);
    }

    @Test
    void keyWithoutAcceptedRoleReturns403() {
        query("reader-secret", WORKFLOWS).statusCode(403);
    }

    @Test
    void scopedKeyReadsOnlyItsNamespace() {
        String key = "team-a-secret";
        query(key, WORKFLOWS).statusCode(200)
                .body("data.getWorkflowInstances.id", contains(WF_A))
                .body("data.getWorkflowInstances[0].taskExecutions.id", contains(TASK_A));
        query(key, WORKFLOWS_FILTERED).statusCode(200).body("data.getWorkflowInstances.id", contains(WF_A));
        query(key, TASKS).statusCode(200).body("data.getTaskExecutions.id", contains(TASK_A));
        query(key, TASKS_PAGED).statusCode(200).body("data.getTaskExecutions.id", contains(TASK_A));

        query(key, workflow(WF_A)).statusCode(200).body("data.getWorkflowInstance.taskExecutions.id", contains(TASK_A));
        query(key, task(TASK_A)).statusCode(200).body("data.getTaskExecution.id", org.hamcrest.Matchers.is(TASK_A));
        query(key, tasksOf(WF_A)).statusCode(200).body("data.getTaskExecutionsByWorkflowInstance.id", contains(TASK_A));
    }

    @Test
    void outOfScopeIdsLookUnknown() {
        String key = "team-a-secret";
        for (String id : new String[] { WF_B, WF_UNKNOWN, "does-not-exist" }) {
            query(key, workflow(id)).statusCode(200).body("data.getWorkflowInstance", nullValue());
            query(key, tasksOf(id)).statusCode(200).body("data.getTaskExecutionsByWorkflowInstance", empty());
        }
        for (String id : new String[] { TASK_B, TASK_UNKNOWN, "does-not-exist:/do/0" }) {
            query(key, task(id)).statusCode(200).body("data.getTaskExecution", nullValue());
        }
    }

    @Test
    void adminReadsEverythingIncludingUnknownNamespace() {
        assertUnrestricted("admin-secret");
    }

    @Test
    void omittedNamespacesGrantAll() {
        assertUnrestricted("all-secret");
    }

    @Test
    void wildcardGrantsAll() {
        assertUnrestricted("wildcard-secret");
    }

    @Test
    void healthStaysOpen() {
        given().get("/q/health/live").then().statusCode(200);
        given().get("/q/health/ready").then().statusCode(200);
    }

    @Test
    void graphQLUiIsNotServed() {
        given().get("/q/graphql-ui/").then().statusCode(404);
    }

    private static void assertUnrestricted(String key) {
        query(key, WORKFLOWS).statusCode(200).body("data.getWorkflowInstances.id", containsInAnyOrder(WF_A, WF_B, WF_UNKNOWN));
        query(key, TASKS).statusCode(200).body("data.getTaskExecutions.id", containsInAnyOrder(TASK_A, TASK_B, TASK_UNKNOWN));
        query(key, task(TASK_UNKNOWN)).statusCode(200).body("data.getTaskExecution.id", org.hamcrest.Matchers.is(TASK_UNKNOWN));
        query(key, workflow(WF_B)).statusCode(200).body("data.getWorkflowInstance.taskExecutions", hasSize(1));
    }
}
