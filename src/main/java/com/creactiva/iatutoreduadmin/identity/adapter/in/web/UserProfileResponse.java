package com.creactiva.iatutoreduadmin.identity.adapter.in.web;

import com.creactiva.iatutoreduadmin.identity.domain.Account;

public record UserProfileResponse(Integer id, String name, String email, String role, String status) {
    public static UserProfileResponse from(Account account) {
        return new UserProfileResponse(account.id(), account.name(), account.email(),
                account.role(), account.studentStatus());
    }
}
