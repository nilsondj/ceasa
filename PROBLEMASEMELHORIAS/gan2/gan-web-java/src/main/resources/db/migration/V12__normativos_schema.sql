-- Módulo Integrações Externas/RH/Diversos — sub-tema 10c (CARQNORMA — Circulares/Boletins
-- Normativos). Gerado a partir de
-- docs-claude/business-rules/10c-crm-correios-normativos-diversos.md — Fase 2.

-- Corresponde a CNORMA/BNORMA no legado — unificadas numa única tabela com discriminador `tipo`
-- (ver nota de correção estrutural em TipoNorma.java).
CREATE TABLE norma_interna (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    tipo                VARCHAR(20) NOT NULL,
    titulo              VARCHAR(200) NOT NULL,
    objetivo            VARCHAR(2000),
    texto               VARCHAR(4000),
    autor               VARCHAR(60) NOT NULL,
    versao              INT NOT NULL DEFAULT 1,
    estagio             VARCHAR(40) NOT NULL,
    data_vigencia       DATE,
    data_divulgacao     DATE,
    versao_otimista     BIGINT NOT NULL DEFAULT 0
);

-- Corresponde aos slots CAT1..CAT7/CAP1..CAP7/CDT1..CDT7 do legado — modelados como lista, não
-- campos discretos (ver nota de correção estrutural do "Bug C" em SlotAprovador.java).
CREATE TABLE norma_interna_aprovador (
    norma_id    BIGINT NOT NULL,
    posicao     INT NOT NULL,
    nome        VARCHAR(60),
    voto        VARCHAR(20) NOT NULL,
    data_voto   DATE,
    PRIMARY KEY (norma_id, posicao),
    CONSTRAINT fk_norma_interna_aprovador FOREIGN KEY (norma_id) REFERENCES norma_interna (id)
);
