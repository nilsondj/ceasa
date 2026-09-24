-- Extensão do módulo Lista de Casamento — sub-tema 11b (Fila de Status de AF para o Site
-- LSTSTATUS e fluxo inverso CapturaAF). Gerado a partir de
-- docs-claude/business-rules/11b-lista-casamento-integracao-site-servicos.md, seções 2-3 — Fase 2.

-- Campos que faltavam em lista_casamento/item_lista_casamento (V21) para suportar o vínculo com o
-- site (NCODSITE+NCOD+NSEQ) e o bloqueio por nota devolvida.
ALTER TABLE lista_casamento ADD COLUMN codigo_site VARCHAR(20);
ALTER TABLE item_lista_casamento ADD COLUMN nota_fiscal_devolvida BIGINT;
ALTER TABLE item_lista_casamento ADD COLUMN sequencia INT;

-- Corresponde a LSTSTATUS.
CREATE TABLE registro_status_af (
    id                      BIGINT AUTO_INCREMENT PRIMARY KEY,
    item_lista_id           BIGINT NOT NULL,
    codigo_lista_site       VARCHAR(20),
    codigo_produto_site     VARCHAR(14),
    sequencia               INT,
    status                  VARCHAR(60) NOT NULL,
    descricao_produto       VARCHAR(200),
    valor_unitario          DECIMAL(15,2),
    codigo_pedido_gan       BIGINT,
    presenteador            VARCHAR(100),
    codigo_nf_venda         BIGINT,
    filial                  VARCHAR(4),
    serie                   VARCHAR(4),
    data_nf_venda           DATE,
    af                      BIGINT,
    origem_af               VARCHAR(1),
    data_autorizacao        DATE,
    hora_autorizacao        TIME,
    data_entrega            DATE,
    data_criacao            TIMESTAMP NOT NULL,
    enviado                 BOOLEAN NOT NULL DEFAULT FALSE,
    data_envio              TIMESTAMP,
    tentativas_envio        INT NOT NULL DEFAULT 0,
    data_ultima_tentativa   TIMESTAMP
);
CREATE INDEX idx_registro_status_af_item ON registro_status_af (item_lista_id);
CREATE INDEX idx_registro_status_af_enviado ON registro_status_af (enviado);
