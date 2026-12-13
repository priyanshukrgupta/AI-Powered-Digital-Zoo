package com.digitalzoo.security;

import java.security.Principal;
import java.util.Set;

public record CurrentUser(String id,String email,String displayName,Set<String> roles,Set<String> permissions) implements Principal {
    @Override public String getName() { return id; }
    public boolean has(String permission) { return permissions.contains(permission); }
}
