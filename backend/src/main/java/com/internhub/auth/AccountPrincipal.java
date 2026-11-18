package com.internhub.auth;

import java.io.Serializable;

public record AccountPrincipal(long id, String username, Role role) implements Serializable {}
