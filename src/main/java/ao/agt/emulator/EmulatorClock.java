package ao.agt.emulator;

import jakarta.enterprise.context.ApplicationScoped;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

@ApplicationScoped
public class EmulatorClock {
    private volatile Clock clock = Clock.systemUTC();

    public Instant now() {
        return clock.instant();
    }

    public void set(Instant instant) {
        clock = Clock.fixed(instant, ZoneOffset.UTC);
    }

    public void reset() {
        clock = Clock.systemUTC();
    }
}
