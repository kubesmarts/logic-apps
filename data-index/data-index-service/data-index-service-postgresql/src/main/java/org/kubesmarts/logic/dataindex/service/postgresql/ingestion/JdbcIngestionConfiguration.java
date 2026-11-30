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
package org.kubesmarts.logic.dataindex.service.postgresql.ingestion;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.time.Duration;

/**
 * MODE 1 raw-table polling.
 */
@ConfigMapping(prefix = "logic.apps.data-index.ingestion.jdbc")
public interface JdbcIngestionConfiguration {

    @WithDefault("true")
    boolean enabled();

    /**
     * Read by the pollers' {@code @Scheduled} expression.
     */
    @WithDefault("1s")
    Duration pollInterval();

    @WithDefault("10000")
    int batchSize();
}
