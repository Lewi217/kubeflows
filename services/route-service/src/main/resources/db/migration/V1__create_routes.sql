CREATE TABLE routes (
    id               varchar(64) PRIMARY KEY,
    name             varchar(128) NOT NULL,
    electric         boolean NOT NULL,
    distance_meters  integer NOT NULL,
    duration_seconds integer NOT NULL
);

CREATE TABLE route_operators (
    route_id varchar(64) NOT NULL REFERENCES routes (id),
    sacco    varchar(16) NOT NULL,
    PRIMARY KEY (route_id, sacco)
);

CREATE TABLE route_stops (
    route_id        varchar(64) NOT NULL REFERENCES routes (id),
    stop_order      integer NOT NULL,
    town            varchar(64) NOT NULL,
    latitude        double precision NOT NULL,
    longitude       double precision NOT NULL,
    distance_meters integer NOT NULL,
    PRIMARY KEY (route_id, stop_order)
);

-- Kept apart from routes so that listing routes does not read the large shapes.
CREATE TABLE route_shapes (
    route_id varchar(64) PRIMARY KEY REFERENCES routes (id),
    geometry text NOT NULL
);
