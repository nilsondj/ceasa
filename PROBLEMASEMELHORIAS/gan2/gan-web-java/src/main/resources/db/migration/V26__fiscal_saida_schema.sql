-- Décimo e último módulo do pipeline Fase 3: Fiscal Saída (NF-e/NFC-e/NFS-e). Gerado a partir de
-- docs-claude/business-rules/02-fiscal-saida-indice.md (+ 02a) — Fase 2. Primeira leva: emissão
-- (número/série/decisão de canal) e resolução de contribuinte. Cálculo de impostos, SEFAZ/
-- cancelamento e NFS-e ficam para extensões futuras, ver README.

-- Campo que faltava em pessoa (V1) para IsContribuinteService (SCADGER->RME).
ALTER TABLE pessoa ADD COLUMN isento_icms BOOLEAN NOT NULL DEFAULT FALSE;

-- Campos que faltavam em parametro_filial (V7) para os tipos DOCNAOFISCAL/MOVFIN_MF e as séries
-- por canal fiscal (GetSerie).
ALTER TABLE parametro_filial ADD COLUMN pnf_dnf BIGINT NOT NULL DEFAULT 0;
ALTER TABLE parametro_filial ADD COLUMN pnf_mf BIGINT NOT NULL DEFAULT 0;
ALTER TABLE parametro_filial ADD COLUMN pserie_dnf VARCHAR(4);
ALTER TABLE parametro_filial ADD COLUMN pserie_mf VARCHAR(4);
ALTER TABLE parametro_filial ADD COLUMN pserie_sat VARCHAR(4);
ALTER TABLE parametro_filial ADD COLUMN pserie_nfc VARCHAR(4);
ALTER TABLE parametro_filial ADD COLUMN pserie_ct VARCHAR(4);

-- Corresponde ao cabeçalho de FRSAID (subconjunto desta primeira leva, ver README).
CREATE TABLE nota_fiscal_saida (
    id                        BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa                   INT NOT NULL,
    filial                    VARCHAR(2) NOT NULL,
    tipo_documento            VARCHAR(4) NOT NULL,
    numero_documento          BIGINT NOT NULL,
    serie                     VARCHAR(2) NOT NULL,
    data_documento            DATE NOT NULL,
    cliente_codigo            VARCHAR(20),
    vendedor_codigo           VARCHAR(20),
    tabela                    VARCHAR(2),
    pedido_origem             BIGINT,
    condicao_pagamento        VARCHAR(2),
    valor_mercadoria          DECIMAL(16,2),
    valor_frete               DECIMAL(15,2),
    valor_despesa_servico     DECIMAL(15,2),
    canal_emissao             VARCHAR(20),
    cancelada                 BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX idx_nota_fiscal_saida_chave ON nota_fiscal_saida (empresa, filial, numero_documento, serie);
CREATE INDEX idx_nota_fiscal_saida_cliente ON nota_fiscal_saida (cliente_codigo);
