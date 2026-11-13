package com.creactiva.iatutoreduadmin.finance.adapter.in.web;

import com.creactiva.iatutoreduadmin.finance.adapter.in.web.FinanceRequests.MembershipRequest;
import com.creactiva.iatutoreduadmin.finance.adapter.in.web.FinanceResponses.MembershipResponse;
import com.creactiva.iatutoreduadmin.finance.application.MembershipService;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/finance/memberships")
public class MembershipController {
    private final MembershipService memberships;

    public MembershipController(MembershipService memberships) {
        this.memberships = memberships;
    }

    @GetMapping
    public List<MembershipResponse> list() {
        return memberships.list().stream().map(MembershipResponse::from).toList();
    }

    @GetMapping("/{id}")
    public MembershipResponse get(@PathVariable Integer id) {
        return MembershipResponse.from(memberships.get(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MembershipResponse create(@Valid @RequestBody MembershipRequest request, Authentication authentication) {
        return MembershipResponse.from(memberships.create(CurrentUser.from(authentication), request.name(),
                request.price(), request.durationDays()));
    }

    @PutMapping("/{id}")
    public MembershipResponse update(@PathVariable Integer id, @Valid @RequestBody MembershipRequest request,
                                     Authentication authentication) {
        return MembershipResponse.from(memberships.update(CurrentUser.from(authentication), id, request.name(),
                request.price(), request.durationDays()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Integer id, Authentication authentication) {
        memberships.delete(CurrentUser.from(authentication), id);
    }
}
