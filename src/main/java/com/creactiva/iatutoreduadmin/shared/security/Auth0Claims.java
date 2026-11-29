package com.creactiva.iatutoreduadmin.shared.security;

/** Nombres de los claims personalizados que la Action Post-Login de Auth0 inyecta bajo el namespace de la API. */
public final class Auth0Claims {
    private Auth0Claims() { }

    public static String roles(String namespace) {
        return namespaced(namespace, "roles");
    }

    public static String namespaced(String namespace, String claim) {
        return (namespace.endsWith("/") ? namespace : namespace + "/") + claim;
    }
}
