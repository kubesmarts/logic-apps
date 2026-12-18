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

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;

import jakarta.json.Json;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Parity with the Quarkus Flow runner's {@code NamespaceAuthorizationServiceTest}.
 */
class NamespaceAuthorizationServiceTest {

    @Test
    void jsonpArrayClaimIsNormalized() {
        var array = Json.createArrayBuilder().add(" team-a ").add("team-b").add("").build();
        assertThat(service(true).authorizedNamespaces(jwt(array))).containsExactlyInAnyOrder("team-a", "team-b");
    }

    @Test
    void jacksonArrayClaimIsNormalized() throws Exception {
        var node = new ObjectMapper().readTree("[\"team-a\",\" team-b \"]");
        assertThat(service(true).authorizedNamespaces(jwt(node))).containsExactlyInAnyOrder("team-a", "team-b");
    }

    @Test
    void serializedJsonArrayClaimIsParsed() {
        assertThat(service(true).authorizedNamespaces(jwt("[\"team-a\",\"team-b\"]"))).containsExactlyInAnyOrder("team-a", "team-b");
    }

    @Test
    void commaSeparatedClaimIsParsed() {
        assertThat(service(true).authorizedNamespaces(jwt("team-a, team-b,,"))).containsExactlyInAnyOrder("team-a", "team-b");
    }

    @Test
    void singleNamespaceClaim() {
        assertThat(service(true).authorizedNamespaces(jwt("team-a"))).containsExactly("team-a");
    }

    @Test
    void collectionValuesAreTrimmedAndBlanksRemoved() {
        assertThat(service(true).authorizedNamespaces(jwt(List.of(" team-a ", " ", "team-b")))).containsExactlyInAnyOrder("team-a", "team-b");
    }

    @Test
    void missingClaimGrantsNothing() {
        assertThat(service(true).scopeOf(invoker().build())).isEqualTo(NamespaceScope.of(Set.of()));
        assertThat(service(true).scopeOf(jwt(null)).isEmpty()).isTrue();
    }

    @Test
    void blankClaimGrantsNothing() {
        assertThat(service(true).scopeOf(jwt("  ")).isEmpty()).isTrue();
    }

    @Test
    void namespacesAttributeTakesPrecedenceOverJwt() {
        SecurityIdentity identity = invoker()
                .setPrincipal(token("team-b"))
                .addAttribute(AuthzConsts.CLAIM_NAMESPACES, Set.of("team-a"))
                .build();
        assertThat(service(true).authorizedNamespaces(identity)).containsExactly("team-a");
    }

    @Test
    void validationDisabledAllowsEverything() {
        assertThat(service(false).scopeOf(invoker().build()).isUnrestricted()).isTrue();
    }

    @Test
    void adminWithoutClaimIsUnrestricted() {
        SecurityIdentity admin = QuarkusSecurityIdentity.builder().setPrincipal(() -> "admin").addRole(AuthzConsts.ROLE_ADMIN).build();
        assertThat(service(true).scopeOf(admin).isUnrestricted()).isTrue();
    }

    @Test
    void noneModeIsUnrestricted() {
        assertThat(service(DataIndexSecurityConfig.Type.NONE, true).scopeOf(QuarkusSecurityIdentity.builder().setAnonymous(true).build())
                .isUnrestricted()).isTrue();
    }

    @Test
    void exactWildcardIsUnrestricted() {
        assertThat(service(true).scopeOf(jwt(" * ")).isUnrestricted()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "team-*", "**", "t*" })
    void nonExactWildcardIsLiteral(String claim) {
        NamespaceScope scope = service(true).scopeOf(jwt(claim));
        assertThat(scope.isUnrestricted()).isFalse();
        assertThat(scope.permits("team-a")).isFalse();
        assertThat(scope.permits(claim)).isTrue();
    }

    @Test
    void matchingIsExactAndCaseSensitive() {
        NamespaceScope scope = service(true).scopeOf(jwt("team-a,team-b"));
        assertThat(scope.permits("team-a")).isTrue();
        assertThat(scope.permits("team-b")).isTrue();
        assertThat(scope.permits("Team-A")).isFalse();
        assertThat(scope.permits("team")).isFalse();
        assertThat(scope.permits(null)).isFalse();
    }

    @Test
    void unrestrictedScopePermitsUnknownNamespace() {
        assertThat(NamespaceScope.UNRESTRICTED.permits(null)).isTrue();
        assertThat(NamespaceScope.UNRESTRICTED.filter("namespace")).isEmpty();
    }

    @Test
    void configuredClaimName() {
        NamespaceAuthorizationService service = service(DataIndexSecurityConfig.Type.OIDC, true, "tenants");
        SecurityIdentity identity = invoker().setPrincipal(token(Map.of("tenants", "team-a", "namespace", "team-b"))).build();
        assertThat(service.authorizedNamespaces(identity)).containsExactly("team-a");
    }

    private static QuarkusSecurityIdentity.Builder invoker() {
        return QuarkusSecurityIdentity.builder().setPrincipal(() -> "invoker").addRole(AuthzConsts.ROLE_INVOKER);
    }

    private static SecurityIdentity jwt(Object namespaceClaim) {
        return invoker().setPrincipal(token(namespaceClaim)).build();
    }

    private static JsonWebToken token(Object namespaceClaim) {
        return token(namespaceClaim == null ? Map.of() : Map.of("namespace", namespaceClaim));
    }

    private static JsonWebToken token(Map<String, Object> claims) {
        return new JsonWebToken() {
            @Override
            public String getName() {
                return "invoker";
            }

            @Override
            public Set<String> getClaimNames() {
                return claims.keySet();
            }

            @Override
            @SuppressWarnings("unchecked")
            public <T> T getClaim(String claimName) {
                return (T) claims.get(claimName);
            }
        };
    }

    private static NamespaceAuthorizationService service(boolean validate) {
        return service(DataIndexSecurityConfig.Type.OIDC, validate);
    }

    private static NamespaceAuthorizationService service(DataIndexSecurityConfig.Type type, boolean validate) {
        return service(type, validate, "namespace");
    }

    private static NamespaceAuthorizationService service(DataIndexSecurityConfig.Type type, boolean validate, String claim) {
        NamespaceAuthorizationService service = new NamespaceAuthorizationService();
        service.config = new DataIndexSecurityConfig() {
            @Override
            public Type type() {
                return type;
            }

            @Override
            public Namespace namespace() {
                return new Namespace() {
                    @Override
                    public String claim() {
                        return claim;
                    }

                    @Override
                    public boolean validate() {
                        return validate;
                    }
                };
            }

            @Override
            public Map<String, ApiKey> apiKeys() {
                return Map.of();
            }
        };
        return service;
    }
}
