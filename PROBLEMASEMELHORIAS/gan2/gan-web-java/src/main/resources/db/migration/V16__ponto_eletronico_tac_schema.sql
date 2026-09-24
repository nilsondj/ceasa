-- Extensão do módulo Integrações Externas/RH/Diversos — sub-tema 10d (Controle de Ponto
-- Eletrônico / TAC). Gerado a partir de
-- docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md, seção 1 — Fase 2.

-- Corresponde a RHPONTO. Hora armazenada em minutos desde a meia-noite (ver Javadoc de Marcacao).
CREATE TABLE marcacao_ponto (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    cracha       VARCHAR(10) NOT NULL,
    data         DATE NOT NULL,
    hora         INT NOT NULL,
    tipo         VARCHAR(5) NOT NULL,
    descartada   BOOLEAN NOT NULL DEFAULT FALSE,
    observacao   VARCHAR(100)
);
CREATE UNIQUE INDEX idx_marcacao_ponto_chave ON marcacao_ponto (cracha, data, hora, tipo);
CREATE INDEX idx_marcacao_ponto_data ON marcacao_ponto (data);

-- Corresponde a RHLIBTAC — exceções de TAC (por filial/funcionário) e liberações de hora extra (HEX).
CREATE TABLE liberacao_tac (
    id                        BIGINT AUTO_INCREMENT PRIMARY KEY,
    tipo                      VARCHAR(10) NOT NULL,
    filial                    VARCHAR(2),
    cracha                    VARCHAR(10),
    data_inicio               DATE NOT NULL,
    data_fim                  DATE,
    hora_inicio_minutos       INT,
    hora_fim_minutos          INT,
    libera_tac                BOOLEAN,
    motivo                    VARCHAR(200),
    data_config               TIMESTAMP NOT NULL,
    usuario_config            VARCHAR(40) NOT NULL
);
CREATE INDEX idx_liberacao_tac_filial ON liberacao_tac (tipo, filial);
CREATE INDEX idx_liberacao_tac_cracha ON liberacao_tac (tipo, cracha);

-- Corresponde a RHCFGTAC.
CREATE TABLE configuracao_tac (
    codigo                              VARCHAR(20) PRIMARY KEY,
    max_horas_dia_minutos               INT NOT NULL,
    max_hora_extra_dia_minutos          INT NOT NULL,
    intervalo_autoliberacao_segundos    INT NOT NULL DEFAULT 1800,
    almoco_obrigatorio                  BOOLEAN NOT NULL DEFAULT FALSE,
    min_almoco_minutos                  INT,
    intervalo_descarte_segundos         INT NOT NULL DEFAULT 900
);

-- Subconjunto de RHCADCARGO relevante ao TAC.
CREATE TABLE cargo_tac (
    codigo_cargo                VARCHAR(20) PRIMARY KEY,
    sujeito_tac                 BOOLEAN NOT NULL DEFAULT FALSE,
    codigo_configuracao_tac     VARCHAR(20)
);

-- Corresponde a RHAFASTAM.
CREATE TABLE afastamento (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    cracha         VARCHAR(10) NOT NULL,
    data_inicio    DATE NOT NULL,
    data_fim       DATE,
    motivo         VARCHAR(100)
);
CREATE INDEX idx_afastamento_cracha ON afastamento (cracha);

-- Corresponde a RHLOGTAC (só a parte de liberação de hora extra, ver LogLiberacaoHe).
CREATE TABLE log_liberacao_he (
    id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
    cracha               VARCHAR(10) NOT NULL,
    filial               VARCHAR(2),
    data_hora            TIMESTAMP NOT NULL,
    usuario_liberador    VARCHAR(40) NOT NULL,
    minutos_liberados    INT NOT NULL,
    autoliberacao        BOOLEAN NOT NULL
);
