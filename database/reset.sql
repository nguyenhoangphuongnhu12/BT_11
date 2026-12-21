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
GO
