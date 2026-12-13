package com.digitalzoo.foundation;
import com.digitalzoo.common.BusinessClock;
import java.time.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
class BusinessClockTest {
 @Test void expiryCalendarUsesZooDateAcrossUtcMidnight(){var clock=Clock.fixed(Instant.parse("2026-11-06T20:00:00Z"),ZoneOffset.UTC);assertThat(new BusinessClock(clock,"Asia/Kolkata").date()).isEqualTo(LocalDate.of(2026,11,7));assertThat(new BusinessClock(clock,"America/New_York").date()).isEqualTo(LocalDate.of(2026,11,6));}
}
