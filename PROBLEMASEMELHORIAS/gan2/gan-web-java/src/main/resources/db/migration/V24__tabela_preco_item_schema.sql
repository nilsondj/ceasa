-- Motor de recálculo de FTABPR (rtabelaE/confmatpr.prg/gertb_mp.prg/rot_dir.prg) dentro de
-- Preços/Frete/Parâmetros. Gerado a partir de
-- docs-claude/business-rules/08b-tabela-preco-celular.md — Fase 2.

-- Corresponde a FTABPR: matriz BNUM (tabela comercial) x BFILIAL (sub-tabela/canal) x BCOD (produto).
CREATE TABLE tabela_preco_item (
    id                          BIGINT AUTO_INCREMENT PRIMARY KEY,
    bnum                        VARCHAR(2) NOT NULL,
    bfilial                     VARCHAR(2) NOT NULL,
    bcod                        VARCHAR(14) NOT NULL,
    servico                     BOOLEAN NOT NULL DEFAULT FALSE,
    preco_etiqueta              DECIMAL(15,2),
    preco_parcela2              DECIMAL(15,2),
    preco_parcela3              DECIMAL(15,2),
    preco_calculado             DECIMAL(15,2),
    margem                      DECIMAL(9,4),
    margem_limite               DECIMAL(9,4),
    markup_ganho                DECIMAL(9,4),
    limite_ganho                DECIMAL(15,2),
    limite_gerencia             DECIMAL(15,2),
    limite_venda                DECIMAL(15,2),
    limite_preco                DECIMAL(15,2),
    comissao_vendedor           DECIMAL(9,4),
    aliquota_icms               DECIMAL(9,4),
    preco_promocional           DECIMAL(15,2),
    condicao_pagamento          VARCHAR(4),
    cond_pagto_promocao         VARCHAR(4),
    valor_juros_promocao        DECIMAL(15,2),
    vigencia_inicio             DATE,
    vigencia_fim                DATE,
    aprovacao                   VARCHAR(40),
    usuario_ultima_alteracao    VARCHAR(40),
    data_ultima_alteracao       TIMESTAMP
);
CREATE UNIQUE INDEX idx_tabela_preco_item_chave ON tabela_preco_item (bnum, bfilial, bcod);
CREATE INDEX idx_tabela_preco_item_bcod ON tabela_preco_item (bcod);
