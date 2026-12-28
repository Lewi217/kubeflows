package devLewi.Kubeflows;

import com.fasterxml.jackson.annotation.JsonRawValue;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/routes")
@Transactional(readOnly = true)
public class RouteController {

	static final String NOTICE = "Simulated data — not affiliated with 2NK or 4NTE";
	static final String ATTRIBUTION = "Road shapes © OpenStreetMap contributors";

	private final RouteRepository routes;
	private final RouteShapeRepository shapes;

	public RouteController(RouteRepository routes, RouteShapeRepository shapes) {
		this.routes = routes;
		this.shapes = shapes;
	}

	@GetMapping
	public RouteList list() {
		return new RouteList(NOTICE, routes.findAllByOrderByName().stream().map(RouteSummary::of).toList());
	}

	/** One route as a GeoJSON Feature, ready to draw on a map. */
	@GetMapping("/{id}")
	public RouteFeature get(@PathVariable String id) {
		Route route = routes.findById(id).orElseThrow(() -> notFound(id));
		RouteShape shape = shapes.findById(id).orElseThrow(() -> notFound(id));
		return new RouteFeature("Feature", NOTICE, ATTRIBUTION, RouteSummary.of(route), shape.getGeometry());
	}

	private static ResponseStatusException notFound(String id) {
		return new ResponseStatusException(HttpStatus.NOT_FOUND, "No route " + id);
	}

	public record RouteList(String notice, List<RouteSummary> routes) {
	}

	public record RouteFeature(String type, String notice, String attribution, RouteSummary properties,
			@JsonRawValue String geometry) {
	}

	public record RouteSummary(String id, String name, List<String> operators, boolean electric,
			int distanceMeters, int durationSeconds, List<Stop> stops) {

		static RouteSummary of(Route route) {
			return new RouteSummary(route.getId(), route.getName(), route.getOperators().stream().sorted().toList(),
					route.isElectric(), route.getDistanceMeters(), route.getDurationSeconds(),
					List.copyOf(route.getStops()));
		}

	}

}
