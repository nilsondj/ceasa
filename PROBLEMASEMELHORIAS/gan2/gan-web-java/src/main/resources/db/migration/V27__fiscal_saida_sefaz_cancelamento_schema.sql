-- Extensão do módulo Fiscal Saída — sub-tema 02c (SEFAZ, cancelamento e monitoramento). Gerado a
-- partir de docs-claude/business-rules/02c-sefaz-cancelamento-monitoramento.md — Fase 2.

-- Campos que faltavam em nota_fiscal_saida (V26) para o cancelamento.
ALTER TABLE nota_fiscal_saida ADD COLUMN usuario_cancelamento VARCHAR(20);
ALTER TABLE nota_fiscal_saida ADD COLUMN data_saida DATE;

-- Corresponde a FR_NFE — tabela de controle central do ciclo de vida do documento fiscal eletrônico.
CREATE TABLE fr_nfe (
    id                       BIGINT AUTO_INCREMENT PRIMARY KEY,
    ent_sai                  VARCHAR(1) NOT NULL,
    keydoc_ori                VARCHAR(20) NOT NULL,
    chave_nf                 VARCHAR(44),
    status                    VARCHAR(30) NOT NULL DEFAULT 'AGUARDANDO_RETORNO',
    stat_canc                 VARCHAR(1),
    stat_inut                 VARCHAR(1),
    prot_canc                 VARCHAR(20),
    dtenv_canc                 DATE,
    hrenv_canc                 TIME,
    dtenv_inut                 DATE,
    just_canc                  VARCHAR(260),
    motivocanc                 VARCHAR(300),
    ultimaobs                  VARCHAR(500),
    data_ret                   DATE,
    hora_ret                   TIME,
    emissao                    TIMESTAMP
);
CREATE UNIQUE INDEX idx_fr_nfe_chave ON fr_nfe (ent_sai, keydoc_ori);
CREATE INDEX idx_fr_nfe_status ON fr_nfe (status);
