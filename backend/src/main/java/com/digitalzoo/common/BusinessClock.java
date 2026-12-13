package com.digitalzoo.common;
import java.time.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
/** Instants stay UTC; calendar expiry and visit dates use the configured zoo zone. */
@Component
public class BusinessClock {
 private final Clock clock;private final ZoneId zone;
 public BusinessClock(Clock clock,@Value("${app.tickets.timezone:Asia/Kolkata}")String timezone){this.clock=clock;this.zone=ZoneId.of(timezone);}
 public LocalDate date(){return LocalDate.now(clock.withZone(zone));}
 public Instant instant(){return clock.instant();}
}
