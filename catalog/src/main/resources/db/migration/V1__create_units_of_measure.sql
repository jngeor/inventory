-- docs/architecture/data-model.md 6.1. The table lands in the catalog schema: Flyway sets it as
-- the default schema (application.yml).

CREATE TABLE units_of_measure (
    id          uuid         NOT NULL,
    code        varchar(10)  NOT NULL,
    name        varchar(50)  NOT NULL,
    active      boolean      NOT NULL,
    version     bigint       NOT NULL,
    created_at  timestamptz  NOT NULL,
    updated_at  timestamptz  NOT NULL,
    CONSTRAINT pk_units_of_measure PRIMARY KEY (id),
    CONSTRAINT uq_units_of_measure_code UNIQUE (code),
    CONSTRAINT ck_units_of_measure_code CHECK (code ~ '^[A-Z0-9]+$'),
    CONSTRAINT ck_units_of_measure_name CHECK (btrim(name) <> '')
);
