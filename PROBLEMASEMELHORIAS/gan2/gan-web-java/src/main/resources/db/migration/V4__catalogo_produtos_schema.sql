-- Schema do módulo Catálogo de Produtos (perfil de desenvolvimento/teste, H2).
-- Gerado a partir de docs-claude/data-model/05-catalogo-produtos-cadastros-tecnicos.md e
-- docs-claude/business-rules/06-catalogo-indice.md (+ 06a/06c) — Fase 2, módulo Catálogo.
--
-- Estende a tabela `produto` (criada em V2 para o módulo Estoque) com os campos de ciclo de
-- vida comercial e custo de reposição, em vez de criar uma segunda tabela de produto — ver
-- nota de escopo em Produto.java.

ALTER TABLE produto ADD COLUMN data_fora_de_linha DATE;
ALTER TABLE produto ADD COLUMN substituido BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE produto ADD COLUMN sku_produto_substituto VARCHAR(14);
ALTER TABLE produto ADD COLUMN bloqueio_pedido_antecipado BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE produto ADD COLUMN custo_reposicao_presente DECIMAL(14,4);
ALTER TABLE produto ADD COLUMN custo_reposicao_avp DECIMAL(14,4);
ALTER TABLE produto ADD COLUMN custo_com_juros DECIMAL(14,4);
ALTER TABLE produto ADD COLUMN custo_retido_atual DECIMAL(14,4);
ALTER TABLE produto ADD COLUMN custo_retido_anterior DECIMAL(14,4);

-- Corresponde a ECADBAR no legado — cadastro de código de barras (EAN), N:1 com produto.
CREATE TABLE codigo_barras (
    id                      BIGINT AUTO_INCREMENT PRIMARY KEY,
    produto_fabricante      VARCHAR(2) NOT NULL,
    produto_codigo          VARCHAR(12) NOT NULL,
    codigo_ean              VARCHAR(14) NOT NULL,
    codigo_ean_fastshop     VARCHAR(14),
    validado                BOOLEAN NOT NULL DEFAULT FALSE,
    usuario                 VARCHAR(20),
    data_cadastro           TIMESTAMP NOT NULL,
    CONSTRAINT fk_codigo_barras_produto FOREIGN KEY (produto_fabricante, produto_codigo) REFERENCES produto (fabricante, codigo),
    CONSTRAINT uq_codigo_barras_ean UNIQUE (codigo_ean),
    CONSTRAINT uq_codigo_barras_produto UNIQUE (produto_fabricante, produto_codigo)
);
