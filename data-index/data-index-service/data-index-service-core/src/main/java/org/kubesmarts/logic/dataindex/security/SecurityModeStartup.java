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

import org.eclipse.microprofile.config.ConfigProvider;
import org.jboss.logging.Logger;

import io.quarkus.runtime.StartupEvent;
import io.quarkus.runtime.configuration.ConfigurationException;
import io.vertx.ext.web.Router;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

@ApplicationScoped
public class SecurityModeStartup {

    private static final Logger LOGGER = Logger.getLogger(SecurityModeStartup.class);
    static final String OIDC_TENANT_ENABLED = "quarkus.oidc.tenant-enabled";

    @Inject
    DataIndexSecurityConfig config;

    void validate(@Observes StartupEvent event) {
        boolean oidcEnabled = ConfigProvider.getConfig().getOptionalValue(OIDC_TENANT_ENABLED, Boolean.class).orElse(true);
        switch (config.type()) {
            case NONE -> LOGGER.warn("Data Index: GraphQL security is disabled (logic.apps.data-index.security.type=NONE). "
                    + "Any client that reaches /graphql can read all workflow data. Use API_KEY or OIDC in production.");
            case API_KEY -> {
                if (config.apiKeys().isEmpty()) {
                    throw new ConfigurationException("logic.apps.data-index.security.type=API_KEY requires at least one "
                            + "logic.apps.data-index.security.api-keys.<name>.secret");
                }
                LOGGER.info("Data Index: API key authentication enabled");
            }
            case OIDC -> {
                if (!oidcEnabled) {
                    throw new ConfigurationException("logic.apps.data-index.security.type=OIDC requires "
                            + OIDC_TENANT_ENABLED + "=true and quarkus.oidc.auth-server-url");
                }
                LOGGER.info("Data Index: OIDC authentication enabled");
            }
        }
        if (config.type() != DataIndexSecurityConfig.Type.OIDC && oidcEnabled) {
            // A second active mechanism would accept tokens the selected mode does not.
            throw new ConfigurationException(OIDC_TENANT_ENABLED + "=true requires logic.apps.data-index.security.type=OIDC");
        }
    }

    /** The GraphQL UI is not served in protected modes. */
    void guardGraphQLUi(@Observes Router router) {
        if (config.type() == DataIndexSecurityConfig.Type.NONE) {
            return;
        }
        router.route(graphQLUiPath() + "*").order(Integer.MIN_VALUE)
                .handler(ctx -> ctx.response().setStatusCode(404).end());
    }

    private static String graphQLUiPath() {
        var cfg = ConfigProvider.getConfig();
        String uiPath = cfg.getOptionalValue("quarkus.smallrye-graphql.ui.root-path", String.class).orElse("graphql-ui");
        if (uiPath.startsWith("/")) {
            return uiPath;
        }
        String nonAppRoot = cfg.getOptionalValue("quarkus.http.non-application-root-path", String.class).orElse("q");
        String root = nonAppRoot.startsWith("/") ? nonAppRoot : "/" + nonAppRoot;
        return (root.endsWith("/") ? root : root + "/") + uiPath;
    }
}
