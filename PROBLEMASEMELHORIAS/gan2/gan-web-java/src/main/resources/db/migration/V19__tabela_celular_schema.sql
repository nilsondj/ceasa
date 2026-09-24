-- Extensão do módulo Preços/Frete/Parâmetros — sub-tema 08b (Tabela de Celular). Gerado a partir
-- de docs-claude/business-rules/08b-tabela-preco-celular.md, seções "FTABCEL"/"imp_celular.prg" —
-- Fase 2. Só o núcleo de importação (FCADCEL/FTABCEL) foi coberto; o motor de recálculo de preço
-- de FTABPR (rtabelaE/confmatpr/gertb_mp) fica fora desta versão, ver README.

-- Corresponde a FCADCEL.
CREATE TABLE plano_celular (
    operadora                  VARCHAR(10) NOT NULL,
    tipo_plano_operadora       VARCHAR(12) NOT NULL,
    ativo                      BOOLEAN NOT NULL DEFAULT FALSE,
    tipo_plano                 VARCHAR(10) NOT NULL,
    tecel                      BOOLEAN NOT NULL DEFAULT FALSE,
    modalidade                 VARCHAR(30) NOT NULL,
    valor_plano                DECIMAL(12,2) NOT NULL DEFAULT 0,
    PRIMARY KEY (operadora, tipo_plano_operadora)
);

-- Corresponde a FCOMCEL.
CREATE TABLE comissao_habilitacao_celular (
    id                        BIGINT AUTO_INCREMENT PRIMARY KEY,
    operadora                 VARCHAR(10) NOT NULL,
    tipo_plano_operadora      VARCHAR(12) NOT NULL,
    ativo                     BOOLEAN NOT NULL DEFAULT TRUE,
    data_fim                  DATE,
    hora_fim                  TIME
);
CREATE INDEX idx_comissao_habilitacao_celular_plano ON comissao_habilitacao_celular (operadora, tipo_plano_operadora);

-- Corresponde a FTABCEL.
CREATE TABLE preco_celular (
    tabela                      VARCHAR(2) NOT NULL,
    produto                     VARCHAR(14) NOT NULL,
    operadora                   VARCHAR(10) NOT NULL,
    tipo_plano_operadora        VARCHAR(12) NOT NULL,
    codigo_plano_tecnico        VARCHAR(6) NOT NULL,
    preco                       DECIMAL(12,2) NOT NULL,
    data_inicio                 DATE NOT NULL,
    data_fim                    DATE NOT NULL,
    rebate_financeiro            DECIMAL(8,2) NOT NULL DEFAULT 0,
    ativo                        BOOLEAN NOT NULL DEFAULT TRUE,
    condicao_pagamento           VARCHAR(2) NOT NULL,
    modalidade                   VARCHAR(30) NOT NULL,
    usuario                       VARCHAR(10) NOT NULL DEFAULT 'PRICEZ',
    data_cadastro                 DATE NOT NULL,
    codigo_rebate                 VARCHAR(20),
    PRIMARY KEY (tabela, produto, operadora, tipo_plano_operadora)
);
CREATE INDEX idx_preco_celular_rebate ON preco_celular (codigo_rebate);
CREATE INDEX idx_preco_celular_operadora_plano ON preco_celular (operadora, tipo_plano_operadora);

-- Contador técnico equivalente a pegaid("ftabcel").
CREATE TABLE sequencia_tecnica_ftabcel (
    codigo    VARCHAR(20) PRIMARY KEY,
    valor     BIGINT NOT NULL DEFAULT 0
);
