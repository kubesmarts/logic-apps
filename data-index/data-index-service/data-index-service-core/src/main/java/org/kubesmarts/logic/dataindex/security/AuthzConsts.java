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

public final class AuthzConsts {

    public static final String ROLE_ADMIN = "flow-admin";
    public static final String ROLE_INVOKER = "flow-invoker";
    public static final String CLAIM_NAMESPACES = "namespaces";
    public static final String ALL_NAMESPACES = "*";

    private AuthzConsts() {
    }
}
