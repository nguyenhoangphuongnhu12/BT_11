-- =====================================================================
-- RESET: XÓA DATABASE websocket_chat CŨ (MẤT TOÀN BỘ DỮ LIỆU) VÀ TẠO LẠI
-- =====================================================================
-- Cách dùng:
--   1. TẮT ứng dụng Spring Boot trước (Ctrl+C ở terminal đang chạy).
--   2. Chạy file này:
--        - SSMS: mở file rồi bấm Execute (F5), hoặc
--        - sqlcmd -S localhost,1433 -U <user> -i database/reset.sql
--   3. Chạy lại ứng dụng: tài khoản nhân viên được tạo lại từ
--      SUPPORT_AGENT_USERNAME / SUPPORT_AGENT_PASSWORD trong .env
--      (mật khẩu băm BCrypt, không ghi vào file SQL này).
-- =====================================================================

USE master;
GO

IF DB_ID(N'websocket_chat') IS NOT NULL
BEGIN
    -- Ngắt mọi kết nối còn mở (nếu quên tắt app) rồi xóa
    ALTER DATABASE websocket_chat SET SINGLE_USER WITH ROLLBACK IMMEDIATE;
    DROP DATABASE websocket_chat;
END
GO

CREATE DATABASE websocket_chat;
GO
USE websocket_chat;
GO

CREATE TABLE dbo.support_agents (
    agent_id      BIGINT IDENTITY(1,1) PRIMARY KEY,
    username      NVARCHAR(50)  NOT NULL CONSTRAINT uk_support_agents_username UNIQUE,
    password_hash NVARCHAR(100) NOT NULL,          -- BCrypt, không lưu mật khẩu gốc
    full_name     NVARCHAR(100) NOT NULL,
    created_at    DATETIME2(6)  NOT NULL
);
GO

CREATE TABLE dbo.conversations (
    conversation_id BIGINT IDENTITY(1,1) PRIMARY KEY,
    customer_name   NVARCHAR(100) NOT NULL,
    customer_email  NVARCHAR(150) NULL,
    status          NVARCHAR(20)  NOT NULL
        CONSTRAINT ck_conversations_status CHECK (status IN (N'WAITING', N'ACTIVE', N'CLOSED')),
    agent_id        BIGINT NULL
        CONSTRAINT fk_conversations_agent REFERENCES dbo.support_agents(agent_id),
    created_at      DATETIME2(6) NOT NULL,
    updated_at      DATETIME2(6) NOT NULL,
    closed_at       DATETIME2(6) NULL,
    version         BIGINT NULL                  -- khóa lạc quan (@Version)
);
GO

CREATE TABLE dbo.chat_messages (
    message_id      BIGINT IDENTITY(1,1) PRIMARY KEY,
    conversation_id BIGINT NOT NULL
        CONSTRAINT fk_chat_messages_conversation REFERENCES dbo.conversations(conversation_id),
    sender_type     NVARCHAR(20)   NOT NULL
        CONSTRAINT ck_chat_messages_sender CHECK (sender_type IN (N'CUSTOMER', N'AGENT', N'SYSTEM')),
    sender_name     NVARCHAR(100)  NOT NULL,
    content         NVARCHAR(1000) NOT NULL,
    sent_at         DATETIME2(6)   NOT NULL
);
GO

CREATE INDEX ix_chat_messages_conversation ON dbo.chat_messages (conversation_id, sent_at);
GO

PRINT N'Đã tạo lại database websocket_chat. Hãy chạy lại ứng dụng để tạo tài khoản nhân viên từ .env';
GO
