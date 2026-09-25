-- Décimo primeiro módulo do pipeline Fase 3 (expansão além do escopo original de 10 módulos, ver
-- docs-claude/00-visao-geral.md e gan-web-java/README.md): Fiscal Entrada e EDI de Compras.
-- Gerado a partir de docs-claude/business-rules/09-fiscal-entrada-edi-indice.md (+ 09a). Primeira
-- leva: fluxo de nota de entrada (duplicidade, restrição CG/AG, prazo de devolução de venda,
-- decisão ERECOMP/EREMAT_CP). Custo/rebate (09b), EDI de reposição (09c) e carga/doca/SAP (09d)
-- ficam para extensões futuras, ver README.

-- Corresponde ao cabeçalho de ERENT (subconjunto desta primeira leva, ver README).
CREATE TABLE nota_fiscal_entrada (
    id                        BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa                   INT NOT NULL,
    filial                    VARCHAR(2) NOT NULL,
    tipo_documento            VARCHAR(2) NOT NULL,
    documento_interno         BIGINT NOT NULL,
    data_interna              DATE,
    documento_externo         BIGINT,
    serie                     VARCHAR(2),
    documento_faturamento     BIGINT,
    serie_faturamento         VARCHAR(2),
    filial_faturamento        VARCHAR(2),
    cfop                      VARCHAR(5),
    fornecedor_codigo         VARCHAR(20),
    valor_mercadoria          DECIMAL(16,2),
    cancelada                 BOOLEAN NOT NULL DEFAULT FALSE,
    usuario                   VARCHAR(20),
    emitida_internamente      BOOLEAN NOT NULL DEFAULT FALSE,
    chave_nfe                 VARCHAR(44)
);
CREATE UNIQUE INDEX idx_nota_fiscal_entrada_chave ON nota_fiscal_entrada (empresa, filial, documento_interno);
CREATE INDEX idx_nota_fiscal_entrada_fornecedor ON nota_fiscal_entrada (fornecedor_codigo);
