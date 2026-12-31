CREATE TABLE trips (
    vehicle_id        varchar(64) NOT NULL,
    departed_at       timestamptz NOT NULL,
    sacco             varchar(16) NOT NULL,
    route_id          varchar(64) NOT NULL,
    from_town         varchar(64) NOT NULL,
    to_town           varchar(64) NOT NULL,
    max_speed_kmh     double precision NOT NULL,
    max_delay_minutes integer NOT NULL,
    distance_meters   double precision NOT NULL,
    last_seen_at      timestamptz NOT NULL,
    arrived_at        timestamptz,
    PRIMARY KEY (vehicle_id, departed_at)
);

CREATE INDEX trips_open ON trips (vehicle_id) WHERE arrived_at IS NULL;
