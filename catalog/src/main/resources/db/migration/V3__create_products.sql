-- docs/architecture/data-model.md 6.3. The table lands in the catalog schema: Flyway sets it as
-- the default schema (application.yml).

CREATE TABLE products (
    id                  uuid           NOT NULL,
    sku                 varchar(64)    NOT NULL,
    name                varchar(200)   NOT NULL,
    description         varchar(1000),
    category_id         uuid           NOT NULL,
    unit_of_measure_id  uuid           NOT NULL,
    minimum_stock       integer        NOT NULL,
    active              boolean        NOT NULL,
    version             bigint         NOT NULL,
    created_at          timestamptz    NOT NULL,
    updated_at          timestamptz    NOT NULL,
    CONSTRAINT pk_products PRIMARY KEY (id),
    CONSTRAINT fk_products_category_id
        FOREIGN KEY (category_id) REFERENCES categories (id),
    CONSTRAINT fk_products_unit_of_measure_id
        FOREIGN KEY (unit_of_measure_id) REFERENCES units_of_measure (id),
    CONSTRAINT ck_products_sku CHECK (sku ~ '^[A-Za-z0-9._-]+$'),
    CONSTRAINT ck_products_name CHECK (btrim(name) <> ''),
    CONSTRAINT ck_products_minimum_stock CHECK (minimum_stock >= 0)
);

CREATE UNIQUE INDEX uq_products_sku ON products (lower(sku));
CREATE INDEX ix_products_category_id ON products (category_id);
CREATE INDEX ix_products_unit_of_measure_id ON products (unit_of_measure_id);
CREATE INDEX ix_products_name_id ON products (name, id);
