-- Таблицы для облачной базы PostgreSQL. Сервер выполняет этот файл сам при каждом запуске
-- (только если задана DATABASE_URL). IF NOT EXISTS: уже созданные таблицы и данные не трогаются.
-- Для SQL Server на своём компьютере используйте sql/01_create_database.sql.

CREATE TABLE IF NOT EXISTS users (
    id            BIGSERIAL    PRIMARY KEY,
    email         VARCHAR(200) NOT NULL UNIQUE,
    name          VARCHAR(100) NOT NULL,
    password_hash VARCHAR(200) NOT NULL,
    created_at    TIMESTAMP    NOT NULL
);

CREATE TABLE IF NOT EXISTS sessions (
    token_hash CHAR(64)  PRIMARY KEY,
    user_id    BIGINT    NOT NULL REFERENCES users(id),
    expires_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS listings (
    id             BIGSERIAL     PRIMARY KEY,
    seller_id      BIGINT        NOT NULL REFERENCES users(id),
    title          VARCHAR(200)  NOT NULL,
    category       VARCHAR(20)   NOT NULL CHECK (category IN ('CONCERT','EVENT','CINEMA')),
    city           VARCHAR(100)  NOT NULL,
    venue          VARCHAR(200)  NOT NULL,
    event_date     TIMESTAMP     NOT NULL,
    description    VARCHAR(1000) NOT NULL,
    original_price INT           NOT NULL CHECK (original_price BETWEEN 1 AND 1000000),
    price          INT           NOT NULL CHECK (price >= 1),
    status         VARCHAR(10)   NOT NULL CHECK (status IN ('DRAFT','ACTIVE','SOLD','CANCELLED')),
    file_name      VARCHAR(100),
    file_hash      CHAR(64),
    file_data      BYTEA,
    created_at     TIMESTAMP     NOT NULL,
    -- цена не выше 80% от номинала (вторая защита, первая в Java)
    CONSTRAINT ck_price_80 CHECK (price * 100 <= original_price * 80),
    -- продаётся или продан только билет с загруженным файлом (вторая защита, первая в Java)
    CONSTRAINT ck_file_before_sale CHECK (status IN ('DRAFT','CANCELLED') OR file_name IS NOT NULL)
);

CREATE TABLE IF NOT EXISTS orders (
    id         BIGSERIAL PRIMARY KEY,
    listing_id BIGINT    NOT NULL UNIQUE REFERENCES listings(id),
    buyer_id   BIGINT    NOT NULL REFERENCES users(id),
    price      INT       NOT NULL,
    commission INT       NOT NULL,
    total      INT       NOT NULL,
    created_at TIMESTAMP NOT NULL
);

-- Один и тот же файл билета нельзя выставить дважды
CREATE UNIQUE INDEX IF NOT EXISTS ux_listings_file ON listings(file_hash)
    WHERE file_hash IS NOT NULL AND status IN ('DRAFT','ACTIVE','SOLD');
