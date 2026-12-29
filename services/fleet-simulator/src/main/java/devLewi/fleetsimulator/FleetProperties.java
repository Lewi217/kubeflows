package devLewi.fleetsimulator;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("fleet")
public record FleetProperties(String sacco, String podName, double timeScale, double passengersPerMinute,
		List<RouteShare> routes) {

	public FleetProperties {
		if (timeScale <= 0 || passengersPerMinute <= 0) {
			throw new IllegalArgumentException("fleet.time-scale and fleet.passengers-per-minute must be above 0");
		}
	}

	/** How many of this pod's vehicles run on a route. */
	public record RouteShare(String id, int vehicles) {
	}

}
