package devLewi.tripprocessor;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("trips")
public record TripProperties(String routeServiceUrl, double speedLimitKmh, double plannedSpeedKmh,
		int delayedAfterMinutes) {
}
