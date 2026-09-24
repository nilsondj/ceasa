-- Extensão do módulo Lista de Casamento — sub-tema 11c (Ficha de Homologação de Produto e
-- Código de Barras). Gerado a partir de
-- docs-claude/business-rules/11c-ficha-homologacao-codigo-barras.md, seções 1, 3 e 4 — Fase 2.

-- Corresponde a EFHPROD (subconjunto relevante ao workflow de aprovação).
CREATE TABLE ficha_homologacao (
    id                              BIGINT AUTO_INCREMENT PRIMARY KEY,
    codigo_produto                  VARCHAR(14) NOT NULL,
    ncm                             VARCHAR(10),
    linha                           VARCHAR(4),
    usuario_aprovacao_comercial     VARCHAR(40),
    data_aprovacao_comercial        DATE,
    usuario_aprovacao_cadastro      VARCHAR(40),
    data_aprovacao_cadastro         DATE,
    usuario_aprovacao_financeira    VARCHAR(40),
    data_aprovacao_financeira       DATE,
    usuario_aprovacao_contabil      VARCHAR(40),
    data_aprovacao_contabil         DATE,
    elegivel_mp_do_bem              BOOLEAN NOT NULL DEFAULT FALSE,
    incentivo_mp_do_bem             BOOLEAN
);
CREATE INDEX idx_ficha_homologacao_produto ON ficha_homologacao (codigo_produto);

-- Corresponde a ECADBAR.
CREATE TABLE registro_codigo_barras (
    id                                    BIGINT AUTO_INCREMENT PRIMARY KEY,
    codigo_produto                        VARCHAR(14) NOT NULL,
    codigo_barra_comercial                VARCHAR(14),
    codigo_barra_original_fabricante      VARCHAR(14),
    codigo_barra_fast_shop                VARCHAR(14),
    tipo_barra                            INT,
    reetiquetado                          BOOLEAN NOT NULL DEFAULT FALSE,
    validado                              BOOLEAN NOT NULL DEFAULT FALSE,
    usuario                               VARCHAR(40)
);
CREATE UNIQUE INDEX idx_registro_codigo_barras_produto ON registro_codigo_barras (codigo_produto);
CREATE UNIQUE INDEX idx_registro_codigo_barras_comercial ON registro_codigo_barras (codigo_barra_comercial);
CREATE UNIQUE INDEX idx_registro_codigo_barras_fast_shop ON registro_codigo_barras (codigo_barra_fast_shop);
