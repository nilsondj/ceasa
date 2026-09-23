-- Schema do módulo Financeiro — primeira versão, escopo restrito a Contas a Receber/Liberação de
-- Crédito (perfil de desenvolvimento/teste, H2). Gerado a partir de
-- docs-claude/business-rules/07a-contas-receber-liberacao-credito.md — Fase 2, módulo Financeiro.

-- Corresponde a TCREC no legado — título de contas a receber (valor negativo = crédito de
-- devolução/troca/nota de crédito).
CREATE TABLE titulo_receber (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa             INT NOT NULL,
    filial              VARCHAR(6) NOT NULL,
    numero_documento    VARCHAR(10) NOT NULL,
    serie               VARCHAR(4) NOT NULL,
    tipo_documento      VARCHAR(10) NOT NULL,
    codigo_cliente      VARCHAR(10) NOT NULL,
    tabela              VARCHAR(4) NOT NULL,
    valor               DECIMAL(14,2) NOT NULL,
    valor_pago          DECIMAL(14,2) NOT NULL DEFAULT 0,
    juros               DECIMAL(14,2) NOT NULL DEFAULT 0,
    desconto            DECIMAL(14,2) NOT NULL DEFAULT 0,
    encargo_cobrado     DECIMAL(14,2) NOT NULL DEFAULT 0,
    encargo_pago        DECIMAL(14,2) NOT NULL DEFAULT 0,
    data_emissao        DATE NOT NULL,
    data_vencimento     DATE NOT NULL,
    data_pagamento      DATE,
    data_baixa          DATE,
    baixado             BOOLEAN NOT NULL DEFAULT FALSE,
    usuario_baixa       VARCHAR(20),
    instrucao           VARCHAR(250),
    transacao           VARCHAR(40),
    versao              BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_titulo_receber_chave ON titulo_receber (empresa, filial, numero_documento, serie);
CREATE INDEX idx_titulo_receber_cliente ON titulo_receber (codigo_cliente);

-- Corresponde a FLIBCRED no legado — autorização de uso de um crédito por alçada.
CREATE TABLE liberacao_credito (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa             INT NOT NULL,
    filial              VARCHAR(6) NOT NULL,
    numero_documento    VARCHAR(10) NOT NULL,
    serie               VARCHAR(4) NOT NULL,
    codigo_cliente      VARCHAR(10) NOT NULL,
    tabela              VARCHAR(4) NOT NULL,
    filial_liberacao    VARCHAR(6) NOT NULL,
    usuario_liberacao   VARCHAR(60) NOT NULL,
    login_operador      VARCHAR(20),
    data_liberacao      TIMESTAMP NOT NULL,
    valor               DECIMAL(14,2) NOT NULL,
    CONSTRAINT uq_liberacao_credito_chave UNIQUE (empresa, filial, numero_documento, serie)
);
