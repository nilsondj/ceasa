-- Nono módulo do pipeline Fase 3: Lista de Casamento. Gerado a partir de
-- docs-claude/business-rules/11a-lista-casamento-ciclo-vida.md, seções 1-2, 5 e 9 — Fase 2.
-- Só o ciclo de vida do cabeçalho/item e a autorização de faturamento foram cobertos nesta
-- primeira versão; ficha de homologação/código de barras (11c) e integração com o site (11b)
-- ficam para uma extensão futura, ver README.

-- Corresponde a LSTCOBS.
CREATE TABLE lista_casamento (
    id                     BIGINT AUTO_INCREMENT PRIMARY KEY,
    codigo_noivo           VARCHAR(20) NOT NULL,
    codigo_noiva           VARCHAR(20) NOT NULL,
    data_casamento         DATE NOT NULL,
    data_encerramento      DATE NOT NULL,
    situacao               VARCHAR(30) NOT NULL DEFAULT 'ATIVA',
    bloqueada              BOOLEAN NOT NULL DEFAULT FALSE,
    conta_credito          VARCHAR(40),
    cep_entrega            VARCHAR(9)
);
CREATE INDEX idx_lista_casamento_noivo ON lista_casamento (codigo_noivo);
CREATE INDEX idx_lista_casamento_noiva ON lista_casamento (codigo_noiva);

-- Corresponde a LSTCASAM.
CREATE TABLE item_lista_casamento (
    id                        BIGINT AUTO_INCREMENT PRIMARY KEY,
    lista_id                  BIGINT NOT NULL REFERENCES lista_casamento(id),
    codigo_produto            VARCHAR(14) NOT NULL,
    tabela                    VARCHAR(2) NOT NULL DEFAULT 'LC',
    codigo_presenteador       VARCHAR(20),
    pedido_venda              BIGINT,
    nota_fiscal_venda         BIGINT,
    af                        BIGINT,
    nota_fiscal_remessa       BIGINT,
    autorizacao_efetivada     BOOLEAN NOT NULL DEFAULT FALSE,
    avulso                    BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_item_lista_casamento_lista ON item_lista_casamento (lista_id);

-- Corresponde a LSTLOG.
CREATE TABLE log_bloqueio_lista (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    lista_id      BIGINT NOT NULL,
    operacao      VARCHAR(2) NOT NULL,
    data          TIMESTAMP NOT NULL,
    login         VARCHAR(40) NOT NULL,
    motivo        VARCHAR(200) NOT NULL
);
CREATE INDEX idx_log_bloqueio_lista_lista ON log_bloqueio_lista (lista_id);
