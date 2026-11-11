package com.creactiva.iatutoreduadmin.identity.domain;

public record Account(Integer id, String name, String email, String passwordHash,
                      String role, String studentStatus) {
}
