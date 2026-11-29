package com.creactiva.iatutoreduadmin.identity.adapter.in.web;

import com.creactiva.iatutoreduadmin.identity.application.UserProfileService;
import com.creactiva.iatutoreduadmin.identity.application.UserSyncService;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Usuario autenticado con Auth0: sincronizacion con el registro local y consulta de perfil. */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {
    private final UserSyncService syncService;
    private final UserProfileService profileService;
    private final JwtIdentityClaimsMapper claimsMapper;

    UserController(UserSyncService syncService, UserProfileService profileService,
                   JwtIdentityClaimsMapper claimsMapper) {
        this.syncService = syncService;
        this.profileService = profileService;
        this.claimsMapper = claimsMapper;
    }

    /** Idempotente; cualquier usuario con JWT valido. */
    @PostMapping("/me/sync")
    public SyncUserResponse sync(Authentication authentication) {
        return SyncUserResponse.from(syncService.sync(claimsMapper.from(authentication)));
    }

    @GetMapping("/{id}")
    public UserProfileResponse profile(@PathVariable Integer id, Authentication authentication) {
        return UserProfileResponse.from(profileService.getProfile(CurrentUser.from(authentication), id));
    }
}
