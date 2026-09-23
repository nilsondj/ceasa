-- Extensão do módulo Integrações Externas/RH/Diversos — sub-tema 10b (PIS/COFINS na entrada,
-- PISCOENT). Gerado a partir de
-- docs-claude/business-rules/10b-controle-st-nfse-piscofins-consignacao.md — Fase 2.

-- Corresponde a PISCOENT no legado — tabela de decisão de PIS/COFINS na entrada, chave
-- CFOP+LINHA+PROD+TIPOMOV+SUFRAMA (linha/produto/tipo de movimento podem ser "TT", curinga).
CREATE TABLE regra_piscoent (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    cfop                VARCHAR(4) NOT NULL,
    linha               VARCHAR(10) NOT NULL,
    produto             VARCHAR(14) NOT NULL,
    tipo_movimento      VARCHAR(2) NOT NULL,
    suframa             BOOLEAN NOT NULL,
    cst_pis             VARCHAR(2) NOT NULL,
    aliquota_pis        DECIMAL(7,4) NOT NULL,
    cst_cofins          VARCHAR(2) NOT NULL,
    aliquota_cofins     DECIMAL(7,4) NOT NULL,
    CONSTRAINT uq_regra_piscoent UNIQUE (cfop, linha, produto, tipo_movimento, suframa)
);
