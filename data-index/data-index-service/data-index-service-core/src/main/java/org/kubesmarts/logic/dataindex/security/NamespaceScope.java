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
import java.util.Optional;
import java.util.Set;

import org.kie.kogito.persistence.api.query.AttributeFilter;
import org.kie.kogito.persistence.api.query.FilterCondition;
import org.kubesmarts.logic.dataindex.graphql.filter.DataIndexAttributeFilter;

/**
 * Namespaces the current caller may read. {@code null} namespaces means unrestricted.
 */
public record NamespaceScope(Set<String> namespaces) {

    public static final NamespaceScope UNRESTRICTED = new NamespaceScope(null);

    public static NamespaceScope of(Set<String> namespaces) {
        return new NamespaceScope(Set.copyOf(namespaces));
    }

    public boolean isUnrestricted() {
        return namespaces == null;
    }

    public boolean isEmpty() {
        return namespaces != null && namespaces.isEmpty();
    }

    public boolean permits(String namespace) {
        return isUnrestricted() || (namespace != null && namespaces.contains(namespace));
    }

    /** Filter restricting a query to this scope, or empty when unrestricted. */
    public Optional<AttributeFilter<?>> filter(String namespaceAttribute) {
        if (isUnrestricted()) {
            return Optional.empty();
        }
        return Optional.of(new DataIndexAttributeFilter<>(namespaceAttribute, FilterCondition.IN, List.copyOf(namespaces)));
    }
}
