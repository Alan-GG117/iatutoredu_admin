package com.creactiva.iatutoreduadmin.identity.adapter.in.web;

import com.creactiva.iatutoreduadmin.identity.domain.TutorAccount;

public record TutorResponse(Integer userId, Integer tutorId, String name, String email, String specialty) {
    public static TutorResponse from(TutorAccount tutor) {
        return new TutorResponse(tutor.account().id(), tutor.tutorId(), tutor.account().name(),
                tutor.account().email(), tutor.specialty());
    }
}
