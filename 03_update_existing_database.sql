-- Для базы, которая уже создана старым скриптом 01. Запустить один раз в SSMS под администратором.
-- 1) Добавляет колонку file_data: теперь файлы билетов хранятся в базе, а не в папке uploads.
-- 2) Запрещает продавать билет без загруженного файла.
USE TicketResale;
GO

IF COL_LENGTH('listings', 'file_data') IS NULL
    ALTER TABLE listings ADD file_data VARBINARY(MAX);
GO

-- Объявления, которые продаются без файла, возвращаем в черновики
UPDATE listings SET status = 'DRAFT'
WHERE status = 'ACTIVE' AND file_name IS NULL;
GO

IF NOT EXISTS (SELECT 1 FROM sys.check_constraints WHERE name = 'ck_file_before_sale')
    ALTER TABLE listings WITH CHECK
        ADD CONSTRAINT ck_file_before_sale CHECK (status IN ('DRAFT','CANCELLED') OR file_name IS NOT NULL);
GO
