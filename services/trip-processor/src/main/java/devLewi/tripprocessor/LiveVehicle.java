package devLewi.tripprocessor;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.time.Instant;
import java.util.List;

/** A vehicle report plus everything worked out from it. This is what the live map shows. */
public record LiveVehicle(@JsonUnwrapped Telemetry report, boolean speeding, boolean delayed, int delayMinutes,
		List<Eta> etas) {

	/**
	 * When a vehicle should reach a town. minutesAway is journey time in the simulated world;
	 * expectedAt is the real clock time, which comes sooner because the simulation runs fast.
	 */
	public record Eta(String town, int minutesAway, Instant expectedAt) {
	}

}
