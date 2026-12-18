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

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.kubesmarts.logic.dataindex.model.WorkflowInstanceStatus;
import org.kubesmarts.logic.dataindex.storage.jpa.entity.TaskInstanceEntity;
import org.kubesmarts.logic.dataindex.storage.jpa.entity.WorkflowInstanceEntity;

import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import static io.restassured.RestAssured.given;

/**
 * Seeds two namespaces plus a placeholder workflow whose namespace is unknown.
 */
abstract class SecuredGraphQLTestBase {

    static final String WF_A = "wf-team-a";
    static final String WF_B = "wf-team-b";
    static final String WF_UNKNOWN = "wf-placeholder";
    static final String TASK_A = WF_A + ":/do/0";
    static final String TASK_B = WF_B + ":/do/0";
    static final String TASK_UNKNOWN = WF_UNKNOWN + ":/do/0";

    @Inject
    EntityManager em;

    @BeforeEach
    @Transactional
    void seed() {
        workflow(WF_A, "team-a");
        workflow(WF_B, "team-b");
        workflow(WF_UNKNOWN, null);
    }

    @AfterEach
    @Transactional
    void cleanup() {
        em.createQuery("DELETE FROM TaskInstanceEntity").executeUpdate();
        em.createQuery("DELETE FROM WorkflowInstanceEntity").executeUpdate();
    }

    private void workflow(String id, String namespace) {
        WorkflowInstanceEntity wf = new WorkflowInstanceEntity();
        wf.setId(id);
        wf.setNamespace(namespace);
        if (namespace != null) {
            wf.setName("wf");
            wf.setVersion("1.0.0");
            wf.setStatus(WorkflowInstanceStatus.COMPLETED);
            wf.setStartedAt(ZonedDateTime.now().minusMinutes(1));
        }
        em.persist(wf);
        TaskInstanceEntity task = new TaskInstanceEntity();
        task.setInstanceId(id);
        task.setTask("/do/0");
        task.setTaskName("step");
        task.setStatus("COMPLETED");
        task.setWorkflowInstance(wf);
        em.persist(task);
        wf.setTaskExecutions(List.of(task));
    }

    static ValidatableResponse query(String bearer, String query) {
        var request = given().contentType(ContentType.JSON).body(Map.of("query", query));
        if (bearer != null) {
            request.header("Authorization", "Bearer " + bearer);
        }
        return request.when().post("/graphql").then();
    }

    static final String WORKFLOWS = "{ getWorkflowInstances(orderBy: {id: ASC}) { id taskExecutions { id } } }";
    static final String WORKFLOWS_FILTERED = "{ getWorkflowInstances(filter: {namespace: {in: [\"team-a\", \"team-b\"]}}, limit: 1, offset: 0) { id } }";
    static final String TASKS = "{ getTaskExecutions { id } }";
    static final String TASKS_PAGED = "{ getTaskExecutions(filter: {taskName: {eq: \"step\"}}, limit: 1, offset: 0) { id } }";

    static String workflow(String id) {
        return "{ getWorkflowInstance(id: \"" + id + "\") { id taskExecutions { id } } }";
    }

    static String task(String id) {
        return "{ getTaskExecution(id: \"" + id + "\") { id } }";
    }

    static String tasksOf(String workflowId) {
        return "{ getTaskExecutionsByWorkflowInstance(workflowInstanceId: \"" + workflowId + "\") { id } }";
    }
}
