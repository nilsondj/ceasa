-- Fecha o restante do sub-tema 10c (Integrações Externas/RH/Diversos): EFABRIC, FOPECEL,
-- FCORREIO, CTRLARQM/CTRLARQD. Gerado a partir de
-- docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seções 2, 5, 6, 7 — Fase 2.

-- Corresponde a EFABRIC.
CREATE TABLE fabricante (
    codigo       VARCHAR(2) PRIMARY KEY,
    nome         VARCHAR(60) NOT NULL,
    bloqueado    BOOLEAN NOT NULL DEFAULT FALSE
);

-- Corresponde a FOPECEL (só os campos com uso confirmado, ver Javadoc de OperadoraCelular).
CREATE TABLE operadora_celular (
    codigo               VARCHAR(10) PRIMARY KEY,
    ativa                BOOLEAN NOT NULL DEFAULT TRUE,
    margem_pos_pago      DECIMAL(7,2) NOT NULL DEFAULT 0
);

-- Corresponde a FCORREIO.
CREATE TABLE objeto_postal (
    id                     BIGINT AUTO_INCREMENT PRIMARY KEY,
    numero_sequencial      BIGINT NOT NULL,
    filial_objeto          VARCHAR(2) NOT NULL,
    tipo                   VARCHAR(2) NOT NULL,
    codigo_objeto          VARCHAR(20),
    validade               DATE,
    empresa                INT,
    filial                 VARCHAR(2),
    numero_documento       BIGINT NOT NULL DEFAULT 0,
    serie                  VARCHAR(3),
    data                   DATE,
    romaneio               BIGINT,
    peso                   DECIMAL(10,3),
    valor                  DECIMAL(14,2)
);
CREATE UNIQUE INDEX idx_objeto_postal_chave ON objeto_postal (numero_sequencial, filial_objeto);
CREATE INDEX idx_objeto_postal_disponivel ON objeto_postal (filial_objeto, tipo, numero_documento, numero_sequencial);
CREATE INDEX idx_objeto_postal_romaneio ON objeto_postal (romaneio, filial);

-- Corresponde a CTRLARQM.
CREATE TABLE arquivo_integracao_frete (
    chave                    VARCHAR(26) PRIMARY KEY,
    empresa                  INT,
    filial                   VARCHAR(2) NOT NULL,
    codigo_transportadora    VARCHAR(7),
    codigo_arquivo           VARCHAR(5) NOT NULL,
    data                     DATE,
    hora                     VARCHAR(8),
    nome_arquivo             VARCHAR(100),
    tracking                 VARCHAR(50),
    reprocessar              BOOLEAN NOT NULL DEFAULT FALSE,
    usuario                  VARCHAR(40)
);

-- Corresponde a CTRLARQD.
CREATE TABLE ocorrencia_arquivo_frete (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    chave_arquivo     VARCHAR(26) NOT NULL REFERENCES arquivo_integracao_frete(chave),
    codigo_evento     VARCHAR(10) NOT NULL,
    cd_filial         VARCHAR(2),
    numero_nf         VARCHAR(10),
    serie             VARCHAR(3)
);
CREATE INDEX idx_ocorrencia_arquivo_frete_nf ON ocorrencia_arquivo_frete (numero_nf);
