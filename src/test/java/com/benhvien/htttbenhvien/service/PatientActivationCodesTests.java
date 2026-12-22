package com.benhvien.htttbenhvien.service;

import java.time.Clock;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class PatientActivationCodesTests {
    @Test void expirationAndRetryLimit() {
        var clock=mock(Clock.class);
        var start=Instant.parse("2026-01-01T00:00:00Z");
        when(clock.instant()).thenReturn(start);
        var codes=new PatientActivationCodes(clock);
        var first=codes.issue(10,"one");
        when(clock.instant()).thenReturn(start.plusSeconds(600));
        assertThat(codes.consume(10,"one",first)).isFalse();
        var second=codes.issue(10,"one");
        for(int i=0;i<5;i++) assertThat(codes.consume(10,"one","invalid")).isFalse();
        assertThat(codes.consume(10,"one",second)).isFalse();
    }

    @Test void exactlyOneRedemptionForSameIdentity() {
        var codes=new PatientActivationCodes();
        var code=codes.issue(12,"verified");
        assertThat(codes.consume(13,"verified",code)).isFalse();
        assertThat(codes.consume(12,"changed",code)).isFalse();
        long successes=java.util.stream.IntStream.range(0,4).parallel()
                .filter(i->codes.consume(12,"verified",code)).count();
        assertThat(successes).isOne();
    }
}
