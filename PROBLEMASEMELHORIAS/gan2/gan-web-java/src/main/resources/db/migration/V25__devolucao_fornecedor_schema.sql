-- Extensão do módulo Integrações Externas/RH/Diversos — sub-tema 10a, Devolução de Compra ao
-- Fornecedor (PDEVCOMP/PDEVCOMPITENS/PDEVFICHAT). Gerado a partir de
-- docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md, seção 9 — Fase 2.

-- Campo que faltava em ficha_tecnica (V9) para suportar o append de NF final ao texto de defeito
-- no fechamento do pedido (ver FechamentoPedidoDevolucaoCompraService).
ALTER TABLE ficha_tecnica ADD COLUMN texto_defeito VARCHAR(200);

-- Corresponde a PDEVCOMP.
CREATE TABLE pedido_devolucao_compra (
    id                          BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa                     INT NOT NULL,
    filial                      VARCHAR(6) NOT NULL,
    fornecedor                  VARCHAR(20) NOT NULL,
    chave_documento_estoque     VARCHAR(40),
    ficha_tecnica_unica_legado  BIGINT,
    valor_icms                  DECIMAL(15,2),
    valor_icms_st               DECIMAL(15,2),
    valor_ipi                   DECIMAL(15,2),
    valor_pis                   DECIMAL(15,2),
    valor_cofins                DECIMAL(15,2),
    valor_frete                 DECIMAL(15,2),
    valor_encargo_compra        DECIMAL(15,2),
    data_criacao                TIMESTAMP NOT NULL,
    numero_nota_fiscal          BIGINT,
    serie_nota_fiscal           VARCHAR(4),
    fechado                     BOOLEAN NOT NULL DEFAULT FALSE,
    data_fechamento             TIMESTAMP
);

-- Corresponde a PDEVCOMPITENS.
CREATE TABLE item_pedido_devolucao_compra (
    id                            BIGINT AUTO_INCREMENT PRIMARY KEY,
    pedido_id                     BIGINT NOT NULL REFERENCES pedido_devolucao_compra(id),
    codigo_produto                VARCHAR(14) NOT NULL,
    quantidade                    DECIMAL(14,3) NOT NULL,
    custo_reposicao_simples       DECIMAL(15,4),
    custo_reposicao_juridico      DECIMAL(15,4),
    custo_reposicao_avp           DECIMAL(15,4),
    rateio_frete                  DECIMAL(15,2),
    bonus                         DECIMAL(15,2),
    codigo_situacao_tributaria    VARCHAR(10)
);
CREATE INDEX idx_item_pedido_devolucao_compra_pedido ON item_pedido_devolucao_compra (pedido_id);

-- Corresponde a PDEVFICHAT.
CREATE TABLE vinculo_ficha_pedido_devolucao (
    id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
    pedido_id          BIGINT NOT NULL,
    ficha_tecnica_id   BIGINT NOT NULL
);
CREATE INDEX idx_vinculo_ficha_pedido_devolucao_pedido ON vinculo_ficha_pedido_devolucao (pedido_id);
