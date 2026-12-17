-- Запустить целиком в SSMS под администратором (Windows Authentication). Один раз.
CREATE DATABASE TicketResale;
GO

-- Пользователь, под которым программа подключается к базе
CREATE LOGIN ticket_app WITH PASSWORD = 'Ticket_App_2026!';
GO
USE TicketResale;
GO
CREATE USER ticket_app FOR LOGIN ticket_app;
ALTER ROLE db_datareader ADD MEMBER ticket_app;
ALTER ROLE db_datawriter ADD MEMBER ticket_app;
GO

-- TABLES
CREATE TABLE users (
    id            BIGINT IDENTITY(1,1) PRIMARY KEY,
    email         NVARCHAR(200) NOT NULL UNIQUE,
    name          NVARCHAR(100) NOT NULL,
    password_hash VARCHAR(200)  NOT NULL,
    created_at    DATETIME2     NOT NULL
);

CREATE TABLE sessions (
    token_hash CHAR(64)  PRIMARY KEY,
    user_id    BIGINT    NOT NULL REFERENCES users(id),
    expires_at DATETIME2 NOT NULL
);

CREATE TABLE listings (
    id             BIGINT IDENTITY(1,1) PRIMARY KEY,
    seller_id      BIGINT         NOT NULL REFERENCES users(id),
    title          NVARCHAR(200)  NOT NULL,
    category       VARCHAR(20)    NOT NULL CHECK (category IN ('CONCERT','EVENT','CINEMA')),
    city           NVARCHAR(100)  NOT NULL,
    venue          NVARCHAR(200)  NOT NULL,
    event_date     DATETIME2      NOT NULL,
    description    NVARCHAR(1000) NOT NULL,
    original_price INT            NOT NULL CHECK (original_price BETWEEN 1 AND 1000000),
    price          INT            NOT NULL CHECK (price >= 1),
    status         VARCHAR(10)    NOT NULL CHECK (status IN ('DRAFT','ACTIVE','SOLD','CANCELLED')),
    file_name      VARCHAR(100),
    file_hash      CHAR(64),
    file_data      VARBINARY(MAX),            -- сам файл билета (PDF/PNG/JPG до 5 МБ)
    created_at     DATETIME2      NOT NULL,
    -- цена не выше 80% от номинала (вторая защита, первая в Java)
    CONSTRAINT ck_price_80 CHECK (price * 100 <= original_price * 80),
    -- продаётся или продан только билет с загруженным файлом (вторая защита, первая в Java)
    CONSTRAINT ck_file_before_sale CHECK (status IN ('DRAFT','CANCELLED') OR file_name IS NOT NULL)
);

CREATE TABLE orders (
    id         BIGINT IDENTITY(1,1) PRIMARY KEY,
    listing_id BIGINT    NOT NULL UNIQUE REFERENCES listings(id),  -- один билет = одна покупка
    buyer_id   BIGINT    NOT NULL REFERENCES users(id),
    price      INT       NOT NULL,
    commission INT       NOT NULL,
    total      INT       NOT NULL,
    created_at DATETIME2 NOT NULL
);
GO

-- Один и тот же файл билета нельзя выставить дважды
CREATE UNIQUE INDEX ux_listings_file ON listings(file_hash)
    WHERE file_hash IS NOT NULL AND status IN ('DRAFT','ACTIVE','SOLD');
GO
