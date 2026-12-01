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
package org.kubesmarts.logic.dataindex.storage.elasticsearch.schema;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.time.Duration;

/**
 * Elasticsearch schema, ILM and transform settings applied at startup.
 *
 * <p>Shares the {@code logic.apps.data-index.elasticsearch} prefix with the storage mapping.
 */
@ConfigMapping(prefix = "logic.apps.data-index.elasticsearch")
public interface ElasticsearchSchemaConfiguration {

    Schema schema();

    Transform transform();

    /**
     * ILM retention for raw event indices. Must be at least {@code transform.time-window}.
     */
    @WithDefault("30d")
    Duration rawEventsRetention();

    interface Schema {

        Init init();

        interface Init {

            /**
             * Create ILM policies, ingest pipelines, index templates and transforms at startup.
             */
            @WithDefault("true")
            boolean enabled();
        }
    }

    interface Transform {

        /**
         * How far back each transform checkpoint looks for raw events.
         */
        @WithDefault("1h")
        Duration timeWindow();

        // Must cover the time between ingest and the document becoming searchable (refresh),
        // otherwise a continuous transform checkpoint can move past it and never pick it up.
        @WithDefault("5s")
        Duration syncDelay();
    }
}
