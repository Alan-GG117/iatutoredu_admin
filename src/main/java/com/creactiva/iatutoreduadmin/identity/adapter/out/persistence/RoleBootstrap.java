package com.creactiva.iatutoreduadmin.identity.adapter.out.persistence;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class RoleBootstrap {
    @Bean
    ApplicationRunner ensureBaseRoles(RoleJpaRepository roles) {
        return args -> {
            for (String roleName : List.of("ESTUDIANTE", "TUTOR", "ASESOR_ACADEMICO", "ADMIN")) {
                if (!roles.existsByName(roleName)) {
                    roles.save(new RoleEntity(roleName));
                }
            }
        };
    }
}
