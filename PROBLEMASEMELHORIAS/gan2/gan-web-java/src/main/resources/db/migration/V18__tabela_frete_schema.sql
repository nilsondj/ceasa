-- Extensão do módulo Preços/Frete/Parâmetros — sub-tema 08c (cálculo de frete cobrado do
-- cliente). Gerado a partir de docs-claude/business-rules/08c-frete-agendamento-entrega.md,
-- seção 1 — Fase 2.

-- Corresponde a ETABFRETE.
CREATE TABLE tabela_frete (
    id                             BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa                        INT NOT NULL,
    filial                         VARCHAR(2) NOT NULL,
    tabela                         VARCHAR(2) NOT NULL,
    tipo_transporte                VARCHAR(3) NOT NULL,
    percentual_linha_branca        DECIMAL(7,4) NOT NULL DEFAULT 0,
    minimo_linha_branca            DECIMAL(14,2) NOT NULL DEFAULT 0,
    percentual_outras_linhas       DECIMAL(7,4) NOT NULL DEFAULT 0,
    minimo_outras_linhas           DECIMAL(14,2) NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX idx_tabela_frete_chave ON tabela_frete (empresa, filial, tabela, tipo_transporte);
