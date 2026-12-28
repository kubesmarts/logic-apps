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

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.Refresh;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;

import jakarta.inject.Inject;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

/**
 * Seeds raw events through the real transforms: two namespaces, plus a task from an emitter that
 * does not send {@code workflowNamespace} and whose workflow is unknown.
 */
@QuarkusTest
@TestProfile(ElasticsearchApiKeySecurityTest.Profile.class)
class ElasticsearchApiKeySecurityTest {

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

    static final String WF_A = "es-wf-team-a";
    static final String WF_B = "es-wf-team-b";
    static final String WF_UNKNOWN = "es-wf-unknown";
    static final String TASK_A = WF_A + ":/do/0";
    static final String TASK_B = WF_B + ":/do/0";
    static final String TASK_UNKNOWN = WF_UNKNOWN + ":/do/0";

    static final String WORKFLOWS = "{ getWorkflowInstances { id taskExecutions { id } } }";
    static final String WORKFLOWS_PAGED = "{ getWorkflowInstances(filter: {id: {in: [\"" + WF_A + "\", \"" + WF_B + "\"]}}, limit: 1, offset: 0) { id } }";
    static final String TASKS = "{ getTaskExecutions { id } }";
    static final String TASKS_PAGED = "{ getTaskExecutions(filter: {taskName: {eq: \"step\"}}, limit: 1, offset: 0) { id } }";

    static boolean seeded;

    @Inject
    ElasticsearchClient client;

    void seed() throws Exception {
        if (seeded) {
            return;
        }
        workflowEvent(WF_A, "team-a");
        workflowEvent(WF_B, "team-b");
        taskEvent(WF_A, "team-a");
        taskEvent(WF_B, "team-b");
        taskEvent(WF_UNKNOWN, null);
        await().atMost(Duration.ofSeconds(60)).untilAsserted(() -> {
            query("admin-secret", WORKFLOWS).body("data.getWorkflowInstances.id", hasItems(WF_A, WF_B));
            query("admin-secret", TASKS).body("data.getTaskExecutions.id", hasItems(TASK_A, TASK_B, TASK_UNKNOWN));
        });
        seeded = true;
    }

    @Test
    void credentialsAndRoles() {
        query(null, WORKFLOWS).statusCode(401);
        query("wrong-secret", WORKFLOWS).statusCode(401);
        query("reader-secret", WORKFLOWS).statusCode(403);
        given().get("/q/health/live").then().statusCode(200);
        given().get("/q/graphql-ui/").then().statusCode(404);
    }

    @Test
    void scopedKeyReadsOnlyItsNamespace() throws Exception {
        seed();
        String key = "team-a-secret";
        query(key, WORKFLOWS).statusCode(200)
                .body("data.getWorkflowInstances.id", contains(WF_A))
                .body("data.getWorkflowInstances[0].taskExecutions.id", contains(TASK_A));
        query(key, WORKFLOWS_PAGED).statusCode(200).body("data.getWorkflowInstances.id", contains(WF_A));
        query(key, TASKS).statusCode(200).body("data.getTaskExecutions.id", contains(TASK_A));
        query(key, TASKS_PAGED).statusCode(200).body("data.getTaskExecutions.id", contains(TASK_A));
        query(key, task(TASK_A)).statusCode(200).body("data.getTaskExecution.id", is(TASK_A));
        query(key, tasksOf(WF_A)).statusCode(200).body("data.getTaskExecutionsByWorkflowInstance.id", contains(TASK_A));

        query(key, workflow(WF_B)).statusCode(200).body("data.getWorkflowInstance", nullValue());
        query(key, workflow("does-not-exist")).statusCode(200).body("data.getWorkflowInstance", nullValue());
        query(key, tasksOf(WF_B)).statusCode(200).body("data.getTaskExecutionsByWorkflowInstance", empty());
        query(key, task(TASK_B)).statusCode(200).body("data.getTaskExecution", nullValue());
        query(key, task(TASK_UNKNOWN)).statusCode(200).body("data.getTaskExecution", nullValue());
    }

    @Test
    void unrestrictedCallersReadEverything() throws Exception {
        seed();
        for (String key : new String[] { "admin-secret", "all-secret", "wildcard-secret" }) {
            query(key, WORKFLOWS).statusCode(200).body("data.getWorkflowInstances.id", hasItems(WF_A, WF_B));
            query(key, TASKS).statusCode(200).body("data.getTaskExecutions.id", hasItems(TASK_A, TASK_B, TASK_UNKNOWN));
            query(key, task(TASK_UNKNOWN)).statusCode(200).body("data.getTaskExecution.id", is(TASK_UNKNOWN));
        }
        query("admin-secret", "{ getTaskExecutions(filter: {id: {in: [\"" + TASK_A + "\", \"" + TASK_B + "\"]}}) { id } }")
                .statusCode(200).body("data.getTaskExecutions.id", containsInAnyOrder(TASK_A, TASK_B));
    }

    private void workflowEvent(String instanceId, String namespace) throws Exception {
        Map<String, Object> event = baseEvent(instanceId, "io.serverlessworkflow.workflow.started.v1");
        event.put("workflowNamespace", namespace);
        event.put("workflowName", "wf");
        event.put("workflowVersion", "1.0.0");
        event.put("status", "RUNNING");
        index("workflow-events-" + LocalDate.now(), event);
    }

    private void taskEvent(String instanceId, String namespace) throws Exception {
        Map<String, Object> event = baseEvent(instanceId, "io.serverlessworkflow.task.started.v1");
        if (namespace != null) {
            event.put("workflowNamespace", namespace);
        }
        event.put("taskName", "step");
        event.put("taskPosition", "/do/0");
        event.put("status", "RUNNING");
        index("task-events-" + LocalDate.now(), event);
    }

    private static Map<String, Object> baseEvent(String instanceId, String eventType) {
        Map<String, Object> event = new HashMap<>();
        event.put("@timestamp", Instant.now().toString());
        event.put("eventType", eventType);
        event.put("instanceId", instanceId);
        event.put("startTime", Instant.now().toEpochMilli());
        return event;
    }

    private void index(String index, Map<String, Object> event) throws Exception {
        client.index(r -> r.index(index).document(event).refresh(Refresh.True));
    }

    static ValidatableResponse query(String bearer, String query) {
        var request = given().contentType(ContentType.JSON).body(Map.of("query", query));
        if (bearer != null) {
            request.header("Authorization", "Bearer " + bearer);
        }
        return request.when().post("/graphql").then();
    }

    static String workflow(String id) {
        return "{ getWorkflowInstance(id: \"" + id + "\") { id } }";
    }

    static String task(String id) {
        return "{ getTaskExecution(id: \"" + id + "\") { id } }";
    }

    static String tasksOf(String workflowId) {
        return "{ getTaskExecutionsByWorkflowInstance(workflowInstanceId: \"" + workflowId + "\") { id } }";
    }
}
