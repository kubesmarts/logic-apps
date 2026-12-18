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

import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.vertx.http.runtime.security.HttpSecurityPolicy;
import io.smallrye.mutiny.Uni;
import io.vertx.ext.web.RoutingContext;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Role check for {@code /graphql}, applied at the HTTP layer so callers get 401/403 rather than
 * a GraphQL error with status 200. Anonymous callers are denied, which triggers the 401 challenge.
 */
@ApplicationScoped
public class GraphQLAccessPolicy implements HttpSecurityPolicy {

    public static final String NAME = "data-index-graphql";

    @Inject
    DataIndexSecurityConfig config;

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Uni<CheckResult> checkPermission(RoutingContext request, Uni<SecurityIdentity> identity,
            AuthorizationRequestContext requestContext) {
        if (config.type() == DataIndexSecurityConfig.Type.NONE) {
            return CheckResult.permit();
        }
        return identity.map(id -> id.hasRole(AuthzConsts.ROLE_ADMIN) || id.hasRole(AuthzConsts.ROLE_INVOKER)
                ? CheckResult.PERMIT
                : CheckResult.DENY);
    }
}
