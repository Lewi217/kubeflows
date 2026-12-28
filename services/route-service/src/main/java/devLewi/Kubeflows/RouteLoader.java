package devLewi.Kubeflows;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Copies the GeoJSON files into Postgres. Only active in the load-routes Job, which sets
 * KUBEFLOWS_LOAD_ROUTES=true. Safe to run again: existing routes are updated.
 */
@Component
@ConditionalOnBooleanProperty("kubeflows.load-routes")
public class RouteLoader implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(RouteLoader.class);

	private final RouteRepository routes;
	private final RouteShapeRepository shapes;
	private final JsonMapper json;

	public RouteLoader(RouteRepository routes, RouteShapeRepository shapes, JsonMapper json) {
		this.routes = routes;
		this.shapes = shapes;
		this.json = json;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) throws IOException {
		Resource[] files = new PathMatchingResourcePatternResolver().getResources("classpath:routes/*.geojson");
		if (files.length == 0) {
			throw new IllegalStateException("No GeoJSON files found in routes/");
		}
		for (Resource file : files) {
			try (InputStream in = file.getInputStream()) {
				JsonNode feature = json.readTree(in);
				RouteProperties p = json.treeToValue(feature.required("properties"), RouteProperties.class);
				routes.save(new Route(p.id(), p.name(), p.electric(), p.distanceMeters(), p.durationSeconds(),
						p.operators(), p.stops()));
				// The shape row points at the route row, so the route must be written first.
				routes.flush();
				shapes.save(new RouteShape(p.id(), feature.required("geometry").toString()));
			}
		}
		log.info("Loaded {} routes", files.length);
	}

	record RouteProperties(String id, String name, Set<String> operators, boolean electric, int distanceMeters,
			int durationSeconds, List<Stop> stops) {
	}

}
