package com.benhvien.htttbenhvien.service;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
final class PatientActivationCodes {
    private static final Duration VALIDITY = Duration.ofMinutes(10);
    private static final int MAX_ATTEMPTS = 5;
    private final SecureRandom random = new SecureRandom();
    private final Map<Integer,Ticket> tickets = new HashMap<>();
    private final Clock clock;

    PatientActivationCodes() { this(Clock.systemUTC()); }
    PatientActivationCodes(Clock clock) { this.clock = clock; }

    private record Ticket(byte[] digest, Instant expires, int attempts) {}

    synchronized String issue(int patientId, String identity) {
        var now = clock.instant();
        tickets.values().removeIf(t -> !now.isBefore(t.expires()));
        byte[] bytes = new byte[6];
        random.nextBytes(bytes);
        String code = HexFormat.of().withUpperCase().formatHex(bytes);
        tickets.put(patientId, new Ticket(digest(identity,code), now.plus(VALIDITY), MAX_ATTEMPTS));
        return code;
    }

    synchronized boolean consume(int patientId, String identity, String supplied) {
        var ticket = tickets.remove(patientId);
        if (ticket == null || !clock.instant().isBefore(ticket.expires())) return false;
        String code = supplied.strip().toUpperCase(Locale.ROOT);
        if (code.matches("[0-9A-F]{12}") && MessageDigest.isEqual(ticket.digest(),digest(identity,code))) return true;
        if (ticket.attempts()>1)
            tickets.put(patientId,new Ticket(ticket.digest(),ticket.expires(),ticket.attempts()-1));
        return false;
    }

    private static byte[] digest(String identity,String code) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(
                    (identity+"\0"+code).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
