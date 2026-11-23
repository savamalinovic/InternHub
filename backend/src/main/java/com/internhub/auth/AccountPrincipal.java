package com.internhub.auth;

import java.io.Serializable;
import com.fasterxml.jackson.annotation.JsonIgnore;

public record AccountPrincipal(long id, String username, Role role, @JsonIgnore long credentialVersion) implements Serializable {
    public AccountPrincipal(long id, String username, Role role) { this(id, username, role, 0); }
}
