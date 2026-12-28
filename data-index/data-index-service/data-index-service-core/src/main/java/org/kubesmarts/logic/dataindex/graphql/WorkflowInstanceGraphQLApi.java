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
package org.kubesmarts.logic.dataindex.graphql;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.microprofile.graphql.Description;
import org.eclipse.microprofile.graphql.GraphQLApi;
import org.eclipse.microprofile.graphql.GraphQLException;
import org.eclipse.microprofile.graphql.Name;
import org.eclipse.microprofile.graphql.NonNull;
import org.eclipse.microprofile.graphql.Query;
import org.kie.kogito.persistence.api.query.AttributeFilter;
import org.kubesmarts.logic.dataindex.api.TaskExecutionStorage;
import org.kubesmarts.logic.dataindex.api.WorkflowInstanceStorage;
import org.kubesmarts.logic.dataindex.graphql.filter.OrderByConverter;
import org.kubesmarts.logic.dataindex.graphql.filter.TaskExecutionFilter;
import org.kubesmarts.logic.dataindex.graphql.filter.TaskExecutionOrderBy;
import org.kubesmarts.logic.dataindex.graphql.filter.WorkflowInstanceFilter;
import org.kubesmarts.logic.dataindex.graphql.filter.WorkflowInstanceOrderBy;
import org.kubesmarts.logic.dataindex.model.TaskExecution;
import org.kubesmarts.logic.dataindex.model.WorkflowInstance;
import org.kubesmarts.logic.dataindex.security.NamespaceAuthorizationService;
import org.kubesmarts.logic.dataindex.security.NamespaceScope;

import jakarta.inject.Inject;

import static org.kubesmarts.logic.dataindex.graphql.filter.FilterConverter.*;

/**
 * GraphQL API for Open Workflow 1.0.0 execution data.
 *
 * <p>Provides queries for:
 * <ul>
 *   <li>Workflow instances (getWorkflowInstance, getWorkflowInstances)
 *   <li>Task executions (getTaskExecution, getTaskExecutions, getTaskExecutionsByWorkflowInstance)
 * </ul>
 *
 * <p><b>Data Index v1.0.0 is read-only</b> - only query operations are supported.
 */
@GraphQLApi
public class WorkflowInstanceGraphQLApi {

    static final int DEFAULT_LIMIT = 50;
    static final int MAX_LIMIT = 1000;

    @Inject
    WorkflowInstanceStorage workflowInstanceStorage;

    @Inject
    TaskExecutionStorage taskExecutionStorage;

    @Inject
    NamespaceAuthorizationService namespaceAuthorization;

    /**
     * Get a single workflow instance by ID.
     *
     * @param id Workflow instance ID
     * @return WorkflowInstance or null if not found
     */
    @Query("getWorkflowInstance")
    @Description("Get a single workflow instance by ID. Returns null if not found.")
    public WorkflowInstance getWorkflowInstance(@Name("id") @NonNull String id) {
        if (id == null || id.isEmpty()) {
            throw new IllegalArgumentException("Workflow instance ID is required");
        }
        WorkflowInstance instance = findAuthorizedWorkflowInstance(id);
        if (instance != null) {
            loadTaskExecutions(instance);
        }
        return instance;
    }

    /**
     * Get multiple workflow instances.
     *
     * @param filter  Optional filter criteria
     * @param orderBy Optional sort order
     * @param limit   Maximum number of results (default {@value #DEFAULT_LIMIT}, max {@value #MAX_LIMIT})
     * @param offset  Number of results to skip
     * @return List of workflow instances matching criteria
     */
    @Query("getWorkflowInstances")
    @Description("Get multiple workflow instances with optional filtering, sorting, and pagination.")
    public List<WorkflowInstance> getWorkflowInstances(
            @Name("filter") WorkflowInstanceFilter filter,
            @Name("orderBy") WorkflowInstanceOrderBy orderBy,
            @Name("limit") @Description("Default 50, maximum 1000.") Integer limit,
            @Name("offset") Integer offset) throws GraphQLException {

        int resolvedLimit = resolveLimit(limit);
        NamespaceScope scope = namespaceAuthorization.currentScope();
        if (scope.isEmpty()) {
            return List.of();
        }

        org.kie.kogito.persistence.api.query.Query<WorkflowInstance> query = workflowInstanceStorage.query();
        query.filter(scoped(convert(filter), scope, workflowInstanceStorage.namespaceAttribute()));

        // Apply ordering
        if (orderBy != null) {
            query.sort(OrderByConverter.convert(orderBy));
        }

        // Apply pagination
        query.limit(resolvedLimit);
        if (offset != null) {
            query.offset(offset);
        }

        List<WorkflowInstance> instances = query.execute();

        // Load task executions for each workflow instance
        instances.forEach(this::loadTaskExecutions);

        return instances;
    }

    /**
     * Get a single task execution by ID.
     *
     * @param id Task execution ID
     * @return TaskExecution or null if not found
     */
    @Query("getTaskExecution")
    @Description("Get a single task execution by ID. Returns null if not found.")
    public TaskExecution getTaskExecution(@Name("id") @NonNull String id) {
        if (id == null || id.isEmpty()) {
            throw new IllegalArgumentException("Task execution ID is required");
        }
        TaskExecution task = taskExecutionStorage.get(id);
        return task != null && namespaceAuthorization.currentScope().permits(task.getNamespace()) ? task : null;
    }

    /**
     * Get multiple task executions with filtering, sorting, and pagination.
     *
     * @param filter  Optional filter criteria
     * @param orderBy Optional sort order
     * @param limit   Maximum number of results (default {@value #DEFAULT_LIMIT}, max {@value #MAX_LIMIT})
     * @param offset  Number of results to skip
     * @return List of task executions matching criteria
     */
    @Query("getTaskExecutions")
    @Description("Get multiple task executions with optional filtering, sorting, and pagination.")
    public List<TaskExecution> getTaskExecutions(
            @Name("filter") TaskExecutionFilter filter,
            @Name("orderBy") TaskExecutionOrderBy orderBy,
            @Name("limit") @Description("Default 50, maximum 1000.") Integer limit,
            @Name("offset") Integer offset) throws GraphQLException {

        int resolvedLimit = resolveLimit(limit);
        NamespaceScope scope = namespaceAuthorization.currentScope();
        if (scope.isEmpty()) {
            return List.of();
        }

        var query = taskExecutionStorage.query();
        query.filter(scoped(convert(filter), scope, taskExecutionStorage.namespaceAttribute()));

        // Apply ordering
        if (orderBy != null) {
            query.sort(OrderByConverter.convert(orderBy));
        }

        // Apply pagination
        query.limit(resolvedLimit);
        if (offset != null) {
            query.offset(offset);
        }

        return query.execute();
    }

    /**
     * Get task executions for a workflow instance (via aggregate navigation).
     *
     * @param workflowInstanceId Workflow instance ID
     * @return List of task executions for this workflow instance
     */
    @Query("getTaskExecutionsByWorkflowInstance")
    @Description("Get task executions for a specific workflow instance.")
    public List<TaskExecution> getTaskExecutionsByWorkflowInstance(@Name("workflowInstanceId") String workflowInstanceId) {
        WorkflowInstance instance = findAuthorizedWorkflowInstance(workflowInstanceId);
        if (instance == null) {
            return List.of();
        }
        loadTaskExecutions(instance);
        return instance.getTaskExecutions() != null ? instance.getTaskExecutions() : List.of();
    }

    /**
     * Load task executions for a workflow instance.
     * <p>
     * In Elasticsearch MODE 2, task executions are stored in a separate index
     * and must be loaded explicitly (unlike PostgreSQL MODE 1 where JPA may have
     * already loaded the relationship).
     * <p>
     * This method uses the TaskExecutionStorage API to find task executions by
     * workflow instance ID and populates the taskExecutions field.
     *
     * @param instance Workflow instance to load task executions for
     */
    private void loadTaskExecutions(WorkflowInstance instance) {
        // Skip if already loaded (PostgreSQL MODE 1 with eager loading)
        if (instance.getTaskExecutions() != null && !instance.getTaskExecutions().isEmpty()) {
            return;
        }

        // Load task executions using storage API
        List<TaskExecution> taskExecutions = taskExecutionStorage.findByWorkflowInstanceId(instance.getId());
        instance.setTaskExecutions(taskExecutions);
    }

    /**
     * Out-of-scope instances are reported as not found, so callers cannot probe other namespaces.
     */
    private WorkflowInstance findAuthorizedWorkflowInstance(String id) {
        WorkflowInstance instance = workflowInstanceStorage.get(id);
        return instance != null && namespaceAuthorization.currentScope().permits(instance.getNamespace()) ? instance : null;
    }

    private static List<AttributeFilter<?>> scoped(List<AttributeFilter<?>> filters, NamespaceScope scope, String namespaceAttribute) {
        List<AttributeFilter<?>> result = new ArrayList<>(filters);
        scope.filter(namespaceAttribute).ifPresent(result::add);
        return result;
    }

    private static int resolveLimit(Integer limit) throws GraphQLException {
        if (limit == null) {
            return DEFAULT_LIMIT;
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new GraphQLException("limit must be between 1 and " + MAX_LIMIT);
        }
        return limit;
    }
}
