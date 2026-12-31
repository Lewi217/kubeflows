package devLewi.tripprocessor;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Remembers the routes from route-service. If that service is down or still empty, vehicles are
 * processed without ETAs and the routes are asked for again a little later.
 */
@Component
public class RouteCatalog {

	private static final Logger log = LoggerFactory.getLogger(RouteCatalog.class);
	private static final Duration TIMEOUT = Duration.ofSeconds(3);
	private static final long RETRY_NANOS = Duration.ofSeconds(15).toNanos();

	private final RestClient http;
	private Map<String, Route> routes = Map.of();
	private Long lastAttempt;

	public RouteCatalog(RestClient.Builder builder, TripProperties properties) {
		SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
		requests.setConnectTimeout(TIMEOUT);
		requests.setReadTimeout(TIMEOUT);
		this.http = builder.baseUrl(properties.routeServiceUrl()).requestFactory(requests).build();
	}

	synchronized Optional<Route> find(String id) {
		if (!routes.containsKey(id) && (lastAttempt == null || System.nanoTime() - lastAttempt > RETRY_NANOS)) {
			lastAttempt = System.nanoTime();
			load();
		}
		return Optional.ofNullable(routes.get(id));
	}

	private void load() {
		try {
			RouteList list = http.get().uri("/api/routes").retrieve().body(RouteList.class);
			routes = list.routes().stream().collect(Collectors.toMap(Route::id, Function.identity()));
			log.info("Loaded {} routes from route-service", routes.size());
		}
		catch (RestClientException ex) {
			log.warn("Cannot load routes, so there are no ETAs for now: {}", ex.getMessage());
		}
	}

	record RouteList(List<Route> routes) {
	}

}
