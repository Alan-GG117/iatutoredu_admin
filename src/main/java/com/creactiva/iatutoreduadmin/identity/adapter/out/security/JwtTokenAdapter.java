package com.creactiva.iatutoreduadmin.identity.adapter.out.security;

import com.creactiva.iatutoreduadmin.identity.application.port.out.AccessTokenIssuer;
import com.creactiva.iatutoreduadmin.identity.domain.Account;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Component
public class JwtTokenAdapter implements AccessTokenIssuer {
    private final JwtEncoder encoder;
    private final long expirationSeconds;
    private final Clock clock = Clock.systemUTC();

    public JwtTokenAdapter(JwtEncoder encoder,
                           @Value("${app.security.jwt.expiration-seconds}") long expirationSeconds) {
        if (expirationSeconds < 60) {
            throw new IllegalArgumentException("JWT expiration must be at least 60 seconds.");
        }
        this.encoder = encoder;
        this.expirationSeconds = expirationSeconds;
    }

    @Override
    public IssuedToken issue(Account account) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("iatutoreduadmin")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(expirationSeconds))
                .subject(account.id().toString())
                .claim("email", account.email())
                .claim("roles", List.of(account.role()))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return new IssuedToken(encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(),
                expirationSeconds);
    }
}
