-- Extensão do módulo Cadastros — auditoria de alterações de cliente (LOG_CLI no legado), gatilho
-- de bloqueio/desbloqueio. Gerado a partir de
-- docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 3 — Fase 2.

CREATE TABLE log_alteracao_cliente (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    pessoa_codigo       VARCHAR(20) NOT NULL,
    campo               VARCHAR(60) NOT NULL,
    valor_anterior      VARCHAR(250),
    valor_novo          VARCHAR(250),
    usuario             VARCHAR(60) NOT NULL,
    data_hora           TIMESTAMP NOT NULL,
    origem              VARCHAR(40) NOT NULL
);
CREATE INDEX idx_log_alteracao_cliente_pessoa ON log_alteracao_cliente (pessoa_codigo, data_hora);
