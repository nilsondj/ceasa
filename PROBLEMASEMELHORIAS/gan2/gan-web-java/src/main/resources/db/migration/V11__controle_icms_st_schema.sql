-- Extensão do módulo Integrações Externas/RH/Diversos — sub-tema 10b (Controle de ICMS-ST,
-- STCONTROLE). Gerado a partir de
-- docs-claude/business-rules/10b-controle-st-nfse-piscofins-consignacao.md — Fase 2.

-- Corresponde a STCONTROLE no legado — controle de recolhimento de ICMS-ST sobre nota de
-- entrada. Não existe estado "pendente" persistido — a ausência de registro é o próprio sinal de
-- pendência (ver nota de escopo em ControleIcmsSt.java).
CREATE TABLE controle_icms_st (
    id                      BIGINT AUTO_INCREMENT PRIMARY KEY,
    cnpj_fornecedor         VARCHAR(14) NOT NULL,
    numero_nota_fiscal      VARCHAR(10) NOT NULL,
    data_emissao_nota       DATE NOT NULL,
    codigo_produto          VARCHAR(14) NOT NULL,
    valor_st                DECIMAL(14,2),
    pago                    BOOLEAN NOT NULL DEFAULT FALSE,
    data_pagamento          DATE,
    observacao_pagamento    VARCHAR(100),
    gare_gerada             BOOLEAN NOT NULL DEFAULT FALSE,
    contabilizado           BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT uq_controle_icms_st UNIQUE (cnpj_fornecedor, numero_nota_fiscal, data_emissao_nota, codigo_produto)
);
