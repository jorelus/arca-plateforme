package ht.arca.plateforme.socle;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** Horloge réglable pour les tests (intérims, verrouillage, codes à 6 chiffres). */
public class HorlogeReglable extends Clock {

    private Instant maintenant = Instant.now();

    public void avancer(Duration duree) { maintenant = maintenant.plus(duree); }
    public void regler(Instant instant) { maintenant = instant; }
    public void reinitialiser() { maintenant = Instant.now(); }

    @Override public ZoneId getZone() { return ZoneOffset.UTC; }
    @Override public Clock withZone(ZoneId zone) { return Clock.fixed(maintenant, zone); }
    @Override public Instant instant() { return maintenant; }
}
