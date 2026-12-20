--liquibase formatted sql

--changeset drivefleet:4-fuel
-- Fuel fill-ups (DRIVE-147, DRIVE-38): the driver logs each fill-up in the app with a photo of the receipt, or the
-- manager enters it in the dashboard. The server compares the litres paid for with what the engine measured
-- (trip fuel since the previous fill-up, and the tank level rise from OBD), and raises a FUEL_GAP alert when the
-- paid litres are more than the company's fuel_gap_pct above it.
-- Receipt photos live in PostgreSQL for the pilot (small, compressed JPEGs, backed up with the database); the
-- system design moves them to object storage (MinIO) later.

-- tank size lets the server turn the OBD fuel level (%) into litres
alter table vehicle add column tank_litres numeric(6, 1);

create table fuel_fillup (
    id              uuid primary key,
    company_id      bigint not null references company (id),
    vehicle_id      bigint not null references vehicle (id),
    driver_id       bigint references driver (id),
    filled_at       timestamp(6) with time zone not null,
    litres          numeric(7, 2) not null,
    amount          numeric(12, 2),
    odometer_km     integer,
    full_tank       boolean not null default true,
    station         varchar(80),
    note            varchar(300),
    lat             double precision,
    lon             double precision,
    -- APP: the driver sent it; DASHBOARD: a manager entered it
    source          varchar(10) not null,
    created_by      bigint references app_user (id),
    -- set when the fuel gap check ran (some hours after the fill-up, once the phone's queued data is in)
    gap_checked_at  timestamp(6) with time zone,
    received_at     timestamp(6) with time zone not null default now()
);
create index fuel_fillup_company_filled_idx on fuel_fillup (company_id, filled_at desc);
create index fuel_fillup_vehicle_filled_idx on fuel_fillup (vehicle_id, filled_at desc);
create index fuel_fillup_unchecked_idx on fuel_fillup (filled_at) where gap_checked_at is null;

create table fuel_receipt (
    fillup_id     uuid primary key references fuel_fillup (id) on delete cascade,
    company_id    bigint not null references company (id),
    content_type  varchar(20) not null,
    size_bytes    integer not null,
    image         bytea not null,
    uploaded_at   timestamp(6) with time zone not null default now()
);

-- trip fuel and tank level per vehicle over time, for the fuel gap check
create index trip_vehicle_started_idx on trip (vehicle_id, started_at) where vehicle_id is not null;
create index obd_reading_vehicle_fuel_idx on obd_reading (vehicle_id, t) where fuel_pct is not null;
