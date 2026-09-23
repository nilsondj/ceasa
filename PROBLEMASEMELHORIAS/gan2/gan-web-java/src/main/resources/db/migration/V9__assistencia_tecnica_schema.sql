-- Schema do módulo Integrações Externas/RH/Diversos — primeira versão, escopo restrito ao núcleo
-- da ficha técnica de assistência (RMA) (perfil de desenvolvimento/teste, H2). Gerado a partir de
-- docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md — Fase 2.

-- Corresponde a EATEC/EATEC_R no legado — ficha técnica de assistência (RMA). Uma única tabela
-- com o flag `arquivada` no lugar das duas tabelas físicas do legado (ver nota de escopo em
-- FichaTecnica.java).
CREATE TABLE ficha_tecnica (
    id                              BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa                         INT NOT NULL,
    filial                          VARCHAR(6) NOT NULL,
    codigo_produto                  VARCHAR(14) NOT NULL,
    numero_serie                    VARCHAR(30) NOT NULL,
    status_ficha                    VARCHAR(40) NOT NULL,
    flag                            VARCHAR(1),
    motivo                          VARCHAR(1),
    classificacao_triagem           INT NOT NULL DEFAULT 0,
    classificacao_triagem_anterior  INT,
    dentro_regra                    VARCHAR(1),
    triada                          BOOLEAN NOT NULL DEFAULT FALSE,
    retriada                        BOOLEAN NOT NULL DEFAULT FALSE,
    doacao_sac                      BOOLEAN NOT NULL DEFAULT FALSE,
    arquivada                       BOOLEAN NOT NULL DEFAULT FALSE,
    data_destino                    TIMESTAMP,
    versao                          BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_ficha_tecnica_produto_serie ON ficha_tecnica (empresa, filial, codigo_produto, numero_serie, arquivada);

-- Corresponde a EATEC_LOG no legado — histórico completo de eventos/status da ficha técnica,
-- gravado exclusivamente por GeraLogAtService.
CREATE TABLE log_ficha_tecnica (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    ficha_id        BIGINT NOT NULL,
    sequencia       INT NOT NULL,
    evento          VARCHAR(40) NOT NULL,
    status          VARCHAR(40) NOT NULL,
    observacao      VARCHAR(250),
    data_inicio     TIMESTAMP NOT NULL,
    data_fim        TIMESTAMP,
    usuario         VARCHAR(60),
    CONSTRAINT fk_log_ficha_tecnica FOREIGN KEY (ficha_id) REFERENCES ficha_tecnica (id)
);
CREATE INDEX idx_log_ficha_tecnica_ficha ON log_ficha_tecnica (ficha_id, sequencia);
