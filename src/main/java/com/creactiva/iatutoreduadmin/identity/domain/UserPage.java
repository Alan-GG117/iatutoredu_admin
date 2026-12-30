package com.creactiva.iatutoreduadmin.identity.domain;

import java.util.List;

/** Pagina de usuarios; {@code page} empieza en 0. */
public record UserPage(List<UserSummary> users, int page, int size, long totalElements, int totalPages) {
    public UserPage {
        users = List.copyOf(users);
    }
}
