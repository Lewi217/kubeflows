package devLewi.fleetsimulator;

import java.util.Arrays;
import java.util.List;
import tools.jackson.databind.JsonNode;

/** A road shape that can be asked "where am I after this many metres?". */
public final class RoadRoute {

	private static final double EARTH_RADIUS_METERS = 6_371_000;

	private final String id;
	private final boolean electric;
	private final List<Stop> stops;
	private final double[] latitudes;
	private final double[] longitudes;
	/** Distance from the start to each point, scaled to match the official route length. */
	private final double[] distances;

	private RoadRoute(String id, boolean electric, List<Stop> stops, double[] latitudes, double[] longitudes,
			double lengthMeters) {
		this.id = id;
		this.electric = electric;
		this.stops = stops;
		this.latitudes = latitudes;
		this.longitudes = longitudes;
		this.distances = new double[latitudes.length];
		for (int i = 1; i < distances.length; i++) {
			distances[i] = distances[i - 1]
					+ metersBetween(latitudes[i - 1], longitudes[i - 1], latitudes[i], longitudes[i]);
		}
		double scale = lengthMeters / distances[distances.length - 1];
		for (int i = 0; i < distances.length; i++) {
			distances[i] *= scale;
		}
	}

	static RoadRoute fromGeoJson(JsonNode feature) {
		JsonNode properties = feature.required("properties");
		JsonNode points = feature.required("geometry").required("coordinates");
		double[] latitudes = new double[points.size()];
		double[] longitudes = new double[points.size()];
		for (int i = 0; i < points.size(); i++) {
			longitudes[i] = points.get(i).get(0).asDouble();
			latitudes[i] = points.get(i).get(1).asDouble();
		}
		List<Stop> stops = properties.required("stops").valueStream()
			.map(stop -> new Stop(stop.required("town").asString(), stop.required("distanceMeters").asDouble()))
			.toList();
		return new RoadRoute(properties.required("id").asString(), properties.required("electric").asBoolean(), stops,
				latitudes, longitudes, properties.required("distanceMeters").asDouble());
	}

	/** Position after the given distance from the first town, moving in a straight line between points. */
	Position positionAt(double meters) {
		int found = Arrays.binarySearch(distances, meters);
		int next = Math.clamp(found >= 0 ? found : -found - 1, 1, distances.length - 1);
		double segment = distances[next] - distances[next - 1];
		double part = segment == 0 ? 0 : Math.clamp((meters - distances[next - 1]) / segment, 0.0, 1.0);
		return new Position(latitudes[next - 1] + part * (latitudes[next] - latitudes[next - 1]),
				longitudes[next - 1] + part * (longitudes[next] - longitudes[next - 1]));
	}

	private static double metersBetween(double lat1, double lon1, double lat2, double lon2) {
		double dLat = Math.toRadians(lat2 - lat1);
		double dLon = Math.toRadians(lon2 - lon1);
		double a = Math.pow(Math.sin(dLat / 2), 2)
				+ Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLon / 2), 2);
		return 2 * EARTH_RADIUS_METERS * Math.asin(Math.sqrt(a));
	}

	String id() {
		return id;
	}

	boolean electric() {
		return electric;
	}

	double lengthMeters() {
		return distances[distances.length - 1];
	}

	String firstTown() {
		return stops.getFirst().town();
	}

	String lastTown() {
		return stops.getLast().town();
	}

	/** Towns between the two ends, such as Thika and Karatina. */
	List<Stop> viaStops() {
		return stops.subList(1, stops.size() - 1);
	}

	record Stop(String town, double distanceMeters) {
	}

	record Position(double latitude, double longitude) {
	}

}
