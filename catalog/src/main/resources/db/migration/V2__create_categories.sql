-- docs/architecture/data-model.md 6.2. The table lands in the catalog schema: Flyway sets it as
-- the default schema (application.yml).

CREATE TABLE categories (
    id                  uuid          NOT NULL,
    name                varchar(100)  NOT NULL,
    description         varchar(500),
    parent_category_id  uuid,
    active              boolean       NOT NULL,
    version             bigint        NOT NULL,
    created_at          timestamptz   NOT NULL,
    updated_at          timestamptz   NOT NULL,
    CONSTRAINT pk_categories PRIMARY KEY (id),
    CONSTRAINT fk_categories_parent_category_id
        FOREIGN KEY (parent_category_id) REFERENCES categories (id),
    CONSTRAINT ck_categories_name CHECK (btrim(name) <> ''),
    CONSTRAINT ck_categories_parent_category_id CHECK (parent_category_id <> id)
);

CREATE UNIQUE INDEX uq_categories_parent_category_id_name
    ON categories (COALESCE(parent_category_id, '00000000-0000-0000-0000-000000000000'), lower(name));
CREATE INDEX ix_categories_parent_category_id ON categories (parent_category_id);
