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

import java.util.Arrays;
import java.util.Collection;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import org.eclipse.microprofile.jwt.JsonWebToken;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.quarkus.security.identity.SecurityIdentity;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;

/**
 * Namespace policy adapted from the Quarkus Flow runner's {@code NamespaceAuthorizationService}.
 * Keep the two in sync.
 */
@ApplicationScoped
public class NamespaceAuthorizationService {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Inject
    DataIndexSecurityConfig config;

    @Inject
    SecurityIdentity securityIdentity;

    public NamespaceScope currentScope() {
        return scopeOf(securityIdentity);
    }

    NamespaceScope scopeOf(SecurityIdentity identity) {
        if (config.type() == DataIndexSecurityConfig.Type.NONE
                || !config.namespace().validate()
                || identity.hasRole(AuthzConsts.ROLE_ADMIN)) {
            return NamespaceScope.UNRESTRICTED;
        }
        Set<String> granted = authorizedNamespaces(identity);
        if (granted.contains(AuthzConsts.ALL_NAMESPACES)) {
            return NamespaceScope.UNRESTRICTED;
        }
        return NamespaceScope.of(granted);
    }

    Set<String> authorizedNamespaces(SecurityIdentity identity) {
        Object attr = identity.getAttribute(AuthzConsts.CLAIM_NAMESPACES);
        if (attr == null) {
            String claim = config.namespace().claim();
            attr = identity.getAttribute(claim);
            if (attr == null && identity.getPrincipal() instanceof JsonWebToken jwt) {
                attr = jwt.getClaim(claim);
            }
        }
        return attr == null ? Set.of() : toSet(attr);
    }

    private Set<String> toSet(Object attr) {
        if (attr instanceof Collection<?> values) {
            return normalize(values.stream());
        }
        if (attr instanceof JsonNode node) {
            if (node.isArray()) {
                return normalize(StreamSupport.stream(node.spliterator(), false));
            }
            return normalize(Stream.of(node));
        }
        if (attr instanceof String raw) {
            String value = raw.trim();
            if (value.startsWith("[") && value.endsWith("]")) {
                try {
                    JsonNode node = MAPPER.readTree(value);
                    if (node.isArray()) {
                        return normalize(StreamSupport.stream(node.spliterator(), false));
                    }
                } catch (Exception ignored) {
                    // Not a JSON array: fall through to the comma-separated form.
                }
            }
            return normalize(Arrays.stream(value.split(",")));
        }
        return normalize(Stream.of(attr));
    }

    private static Set<String> normalize(Stream<?> values) {
        return values.map(NamespaceAuthorizationService::asString)
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(ns -> !ns.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    private static String asString(Object value) {
        if (value == null || value == JsonValue.NULL) {
            return null;
        }
        if (value instanceof JsonString s) {
            return s.getString();
        }
        if (value instanceof JsonNode node) {
            return node.isNull() || node.isMissingNode() ? null : node.asText();
        }
        return value.toString();
    }
}
