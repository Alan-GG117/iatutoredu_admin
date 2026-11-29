package com.creactiva.iatutoreduadmin.shared.security;

/** Id de USUARIO resuelto a partir del {@code auth0_sub}; viaja como "details" del token autenticado. */
public record LocalUserReference(Integer userId) {
}
