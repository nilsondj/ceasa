-- Extensão do módulo Preços/Frete/Parâmetros — sub-tema 08d (Natureza de Operação/CFOP,
-- Calendário/Feriado, Dias de Impressão de Remessa). Gerado a partir de
-- docs-claude/business-rules/08d-natureza-operacao-calendario.md — Fase 2.

-- Corresponde a TFERIADO no legado — consultado por feriado(), a função de feriado mais usada
-- no sistema.
CREATE TABLE feriado (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    data        DATE NOT NULL,
    descricao   VARCHAR(100),
    CONSTRAINT uq_feriado_data UNIQUE (data)
);

-- Corresponde a ECALEND no legado — feriados com granularidade nacional/estadual/municipal,
-- consultados por eh_feriado()/retorna_dia_util(). Mecanismo independente de TFERIADO.
CREATE TABLE feriado_regional (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    uf              VARCHAR(2),
    cidade_codigo   INT,
    mes             INT NOT NULL,
    dia             INT NOT NULL,
    ano             INT,
    descricao       VARCHAR(100)
);
CREATE INDEX idx_feriado_regional_mes_dia ON feriado_regional (mes, dia);

-- Corresponde a DIASIMPRM no legado (só os 7 campos por dia da semana — ver nota de escopo em
-- PrazoRemessaFilial.java sobre a coluna homônima DIASIMPRM.DIASIMPRM, nunca gravada).
CREATE TABLE prazo_remessa_filial (
    filial      VARCHAR(6) PRIMARY KEY,
    domingo     INT NOT NULL,
    segunda     INT NOT NULL,
    terca       INT NOT NULL,
    quarta      INT NOT NULL,
    quinta      INT NOT NULL,
    sexta       INT NOT NULL,
    sabado      INT NOT NULL
);

-- Tabela de decisão configurável para o sufixo de CFOP por tipo de movimento — substitui os 66
-- blocos `case` hardcoded de Retorna_CfOP() no legado (ver correção estrutural do bug [C3] em
-- CfopService.java).
CREATE TABLE sufixo_cfop (
    id                              BIGINT AUTO_INCREMENT PRIMARY KEY,
    tipo_movimento                  VARCHAR(2) NOT NULL,
    com_substituicao_tributaria     BOOLEAN NOT NULL,
    sufixo                          VARCHAR(3) NOT NULL,
    CONSTRAINT uq_sufixo_cfop UNIQUE (tipo_movimento, com_substituicao_tributaria)
);
