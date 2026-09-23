-- Schema do módulo Preços/Frete/Parâmetros — primeira versão, escopo restrito ao gerador de
-- identificadores e rotação de série fiscal (perfil de desenvolvimento/teste, H2). Gerado a
-- partir de docs-claude/business-rules/08a-parametros-sparamto.md — Fase 2, módulo Preços/Frete/
-- Parâmetros.

-- Corresponde a SPARAMTO no legado — só os campos usados pelo gerador de IDs/rotação de série.
CREATE TABLE parametro_filial (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa     INT NOT NULL,
    filial      VARCHAR(6) NOT NULL,
    pnf         BIGINT NOT NULL DEFAULT 0,
    pnf_e       BIGINT NOT NULL DEFAULT 0,
    pnf_b       BIGINT NOT NULL DEFAULT 0,
    pdocint     BIGINT NOT NULL DEFAULT 0,
    pnfce       BIGINT NOT NULL DEFAULT 0,
    pserie      VARCHAR(4) NOT NULL DEFAULT '1',
    pserienfe   VARCHAR(4) NOT NULL DEFAULT '1',
    CONSTRAINT uq_parametro_filial UNIQUE (empresa, filial)
);

-- Simula, por tipo+filial, uma SEQUENCE nativa do Oracle (SQ_<TABELA>_<FILIAL>) — o mecanismo
-- "novo" de numeração para o qual o legado está migrando, controlado pela régua
-- _SEQUENCES_INATIVAS.
CREATE TABLE contador_sequencia (
    id      BIGINT AUTO_INCREMENT PRIMARY KEY,
    tipo    VARCHAR(20) NOT NULL,
    filial  VARCHAR(6) NOT NULL,
    valor   BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_contador_sequencia UNIQUE (tipo, filial)
);
