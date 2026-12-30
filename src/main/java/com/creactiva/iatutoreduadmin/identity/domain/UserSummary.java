package com.creactiva.iatutoreduadmin.identity.domain;

/** Datos de USUARIO para listados; los ids de perfil solo se consultan en el detalle ({@link Account}). */
public record UserSummary(Integer id, String name, String email, String role, boolean active) {
}
