package devLewi.tripprocessor;

import java.util.List;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Keeps the latest state of each vehicle in Redis at vehicle:&lt;id&gt; and announces every change on
 * the vehicle-updates channel. Vehicles that stop reporting disappear after 30 seconds.
 */
@Component
public class LiveVehicleStore {

	/** Redis runs this as one step, so two pods cannot overwrite a newer report with an older one. */
	private static final DefaultRedisScript<Long> SAVE_IF_NEWER = new DefaultRedisScript<>("""
			local old = redis.call('HGET', KEYS[1], 'time')
			if old and tonumber(old) >= tonumber(ARGV[1]) then return 0 end
			redis.call('HSET', KEYS[1], 'time', ARGV[1], 'json', ARGV[2])
			redis.call('EXPIRE', KEYS[1], 30)
			redis.call('PUBLISH', 'vehicle-updates', ARGV[2])
			return 1
			""", Long.class);

	private final StringRedisTemplate redis;
	private final JsonMapper json;

	public LiveVehicleStore(StringRedisTemplate redis, JsonMapper json) {
		this.redis = redis;
		this.json = json;
	}

	void save(LiveVehicle vehicle) {
		Telemetry report = vehicle.report();
		redis.execute(SAVE_IF_NEWER, List.of("vehicle:" + report.vehicleId()),
				String.valueOf(report.timestamp().toEpochMilli()), json.writeValueAsString(vehicle));
	}

}
