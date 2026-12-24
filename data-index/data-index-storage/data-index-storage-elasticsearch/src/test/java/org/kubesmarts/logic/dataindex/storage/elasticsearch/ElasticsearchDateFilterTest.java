/*
 * Copyright 2024 KubeSmarts Authors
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
package org.kubesmarts.logic.dataindex.storage.elasticsearch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.kie.kogito.persistence.api.query.FilterCondition.EQUAL;
import static org.kie.kogito.persistence.api.query.FilterCondition.GT;
import static org.kie.kogito.persistence.api.query.FilterCondition.GTE;
import static org.kie.kogito.persistence.api.query.FilterCondition.IN;
import static org.kie.kogito.persistence.api.query.FilterCondition.LT;
import static org.kie.kogito.persistence.api.query.FilterCondition.LTE;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kie.kogito.persistence.api.query.FilterCondition;
import org.kubesmarts.logic.dataindex.model.TaskExecution;
import org.kubesmarts.logic.dataindex.model.WorkflowInstance;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.Refresh;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

/**
 * Date filters against the production index templates, with dates stored as the transforms write them (epoch millis).
 */
@QuarkusTest
class ElasticsearchDateFilterTest {

    private static final String WORKFLOW_INDEX = "workflow-instances";
    private static final String TASK_INDEX = "task-executions";
    private static final String OLD = "date-filter-old:do/0";
    private static final String RECENT = "date-filter-recent:do/0";
    private static final ZonedDateTime OLD_DATE = ZonedDateTime.parse("2026-01-01T00:00:00Z");
    private static final ZonedDateTime CUTOFF = ZonedDateTime.parse("2026-06-01T00:00:00-03:00");
    private static final ZonedDateTime RECENT_DATE = ZonedDateTime.parse("2026-12-01T00:00:00Z");

    @Inject
    ElasticsearchClient client;

    @BeforeEach
    void setUp() throws Exception {
        for (String index : List.of(WORKFLOW_INDEX, TASK_INDEX)) {
            index(index, OLD, OLD_DATE);
            index(index, RECENT, RECENT_DATE);
        }
    }

    @AfterEach
    void tearDown() throws Exception {
        for (String index : List.of(WORKFLOW_INDEX, TASK_INDEX)) {
            for (String id : List.of(OLD, RECENT)) {
                client.delete(d -> d.index(index).id(id).refresh(Refresh.True));
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "startedAt", "endedAt", "lastUpdate" })
    void filtersWorkflowInstancesByDate(String field) {
        assertThat(findWorkflows(field, LT, CUTOFF)).containsExactly(OLD);
        assertThat(findWorkflows(field, LTE, OLD_DATE)).containsExactly(OLD);
        assertThat(findWorkflows(field, GT, CUTOFF)).containsExactly(RECENT);
        assertThat(findWorkflows(field, GTE, RECENT_DATE)).containsExactly(RECENT);
        assertThat(findWorkflows(field, EQUAL, OLD_DATE)).containsExactly(OLD);
    }

    @Test
    void filtersTaskExecutionsByDate() {
        List<String> ids = new ElasticsearchQuery<>(client, TASK_INDEX, TaskExecution.class)
                .filter(List.of(new TestAttributeFilter<>("id", IN, List.of(OLD, RECENT)),
                        new TestAttributeFilter<>("startedAt", LT, CUTOFF)))
                .execute().stream().map(TaskExecution::getId).toList();

        assertThat(ids).containsExactly(OLD);
    }

    private List<String> findWorkflows(String field, FilterCondition condition, ZonedDateTime value) {
        return new ElasticsearchQuery<>(client, WORKFLOW_INDEX, WorkflowInstance.class)
                .filter(List.of(new TestAttributeFilter<>("id", IN, List.of(OLD, RECENT)),
                        new TestAttributeFilter<>(field, condition, value)))
                .execute().stream().map(WorkflowInstance::getId).toList();
    }

    private void index(String index, String id, ZonedDateTime date) throws Exception {
        long millis = date.toInstant().toEpochMilli();
        client.index(i -> i.index(index).id(id).refresh(Refresh.True)
                .document(Map.of("id", id, "startedAt", millis, "endedAt", millis, "lastUpdate", millis)));
    }
}
