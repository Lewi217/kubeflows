package devLewi.tripprocessor;

import java.util.List;

/** The parts of a route-service route that ETAs need. */
public record Route(String id, double distanceMeters, List<Stop> stops) {

	public record Stop(String town, double distanceMeters) {
	}

	/** The towns in driving order, with distances measured from where the trip started. */
	List<Stop> stopsFrom(String town) {
		if (stops.getFirst().town().equals(town)) {
			return stops;
		}
		return stops.reversed().stream().map(s -> new Stop(s.town(), distanceMeters - s.distanceMeters())).toList();
	}

}
