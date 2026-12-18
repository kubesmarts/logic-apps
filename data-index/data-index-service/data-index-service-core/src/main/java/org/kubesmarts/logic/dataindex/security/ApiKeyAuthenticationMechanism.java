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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import io.quarkus.security.AuthenticationFailedException;
import io.quarkus.security.identity.IdentityProviderManager;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.runtime.QuarkusPrincipal;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.quarkus.vertx.http.runtime.security.ChallengeData;
import io.quarkus.vertx.http.runtime.security.HttpAuthenticationMechanism;
import io.smallrye.mutiny.Uni;
import io.vertx.ext.web.RoutingContext;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Bearer API key authentication, adapted from the Quarkus Flow runner's {@code ApiKeyAuthenticationMechanism}.
 */
@ApplicationScoped
public class ApiKeyAuthenticationMechanism implements HttpAuthenticationMechanism {

    private static final String BEARER = "bearer ";

    @Inject
    DataIndexSecurityConfig config;

    @Override
    public Uni<SecurityIdentity> authenticate(RoutingContext context, IdentityProviderManager identityProviderManager) {
        if (config.type() != DataIndexSecurityConfig.Type.API_KEY) {
            return Uni.createFrom().nullItem();
        }
        String header = context.request().getHeader("Authorization");
        if (header == null || header.isBlank()) {
            return Uni.createFrom().nullItem();
        }
        if (!header.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            return Uni.createFrom().failure(new AuthenticationFailedException("Expected Authorization: Bearer <api-key>"));
        }
        byte[] submitted = header.substring(BEARER.length()).trim().getBytes(StandardCharsets.UTF_8);
        if (submitted.length == 0) {
            return Uni.createFrom().failure(new AuthenticationFailedException("Empty API key"));
        }
        // Compare against every key so the response time does not reveal which key matched.
        Map.Entry<String, DataIndexSecurityConfig.ApiKey> match = null;
        for (Map.Entry<String, DataIndexSecurityConfig.ApiKey> entry : config.apiKeys().entrySet()) {
            if (MessageDigest.isEqual(entry.getValue().secret().getBytes(StandardCharsets.UTF_8), submitted) && match == null) {
                match = entry;
            }
        }
        if (match == null) {
            return Uni.createFrom().failure(new AuthenticationFailedException("Invalid API key"));
        }
        DataIndexSecurityConfig.ApiKey key = match.getValue();
        return Uni.createFrom().item(QuarkusSecurityIdentity.builder()
                .setPrincipal(new QuarkusPrincipal(match.getKey()))
                .addRoles(key.roles())
                .addAttribute(AuthzConsts.CLAIM_NAMESPACES, normalize(key.namespaces().orElse(Set.of(AuthzConsts.ALL_NAMESPACES))))
                .build());
    }

    @Override
    public Uni<ChallengeData> getChallenge(RoutingContext context) {
        if (config.type() != DataIndexSecurityConfig.Type.API_KEY) {
            return Uni.createFrom().nullItem();
        }
        return Uni.createFrom().item(new ChallengeData(401, "WWW-Authenticate", "Bearer"));
    }

    private static Set<String> normalize(Set<String> namespaces) {
        return namespaces.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(ns -> !ns.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }
}
