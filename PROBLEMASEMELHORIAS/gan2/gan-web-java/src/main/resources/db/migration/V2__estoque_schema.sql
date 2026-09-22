-- Schema do módulo Estoque (perfil de desenvolvimento/teste, H2).
-- Gerado a partir de docs-claude/data-model/04-estoque-movimentacao-wms.md e
-- docs-claude/business-rules/03a-03d (Fase 2, módulo Estoque).

CREATE TABLE produto (
    fabricante  VARCHAR(2) NOT NULL,
    codigo      VARCHAR(12) NOT NULL,
    descricao   VARCHAR(53) NOT NULL,
    tipo_item   VARCHAR(1) NOT NULL DEFAULT 'P',
    ativo       BOOLEAN NOT NULL DEFAULT TRUE,
    fora_de_linha BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (fabricante, codigo)
);

CREATE TABLE estoque (
    id                          BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_codigo              INTEGER NOT NULL,
    empresa_filial              VARCHAR(6) NOT NULL,
    produto_fabricante          VARCHAR(2) NOT NULL,
    produto_codigo              VARCHAR(12) NOT NULL,
    quantidade_inicial          DECIMAL(14,3) NOT NULL DEFAULT 0,
    quantidade_atual            DECIMAL(14,3) NOT NULL DEFAULT 0,
    quantidade_reservada        DECIMAL(14,3) NOT NULL DEFAULT 0,
    custo_medio                 DECIMAL(14,4) NOT NULL DEFAULT 0,
    data_ultima_atualizacao     TIMESTAMP,
    versao                      BIGINT DEFAULT 0,
    CONSTRAINT fk_estoque_empresa FOREIGN KEY (empresa_codigo, empresa_filial) REFERENCES empresa (codigo, filial),
    CONSTRAINT fk_estoque_produto FOREIGN KEY (produto_fabricante, produto_codigo) REFERENCES produto (fabricante, codigo),
    CONSTRAINT uq_estoque_chave UNIQUE (empresa_codigo, empresa_filial, produto_fabricante, produto_codigo)
);

CREATE TABLE movimento_estoque (
    id                      BIGINT AUTO_INCREMENT PRIMARY KEY,
    estoque_id              BIGINT NOT NULL,
    tipo                    VARCHAR(30) NOT NULL,
    quantidade              DECIMAL(14,3) NOT NULL,
    custo_unitario          DECIMAL(14,4),
    data_movimento          TIMESTAMP NOT NULL,
    documento_referencia    VARCHAR(60),
    usuario                 VARCHAR(20),
    observacao              VARCHAR(250),
    CONSTRAINT fk_movimento_estoque FOREIGN KEY (estoque_id) REFERENCES estoque (id)
);

-- Equivalente ao índice 03 de EMOVIMTO no legado (MEMP+MFIL+MCOD+DTOS(MDT)), cuja ausência
-- causava full table scan — ver AGENTS.md e docs-claude/00-visao-geral.md, seção Convenções.
CREATE INDEX ix_movimento_estoque_estoque_data ON movimento_estoque (estoque_id, data_movimento);

CREATE TABLE reserva_estoque (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    estoque_id          BIGINT NOT NULL,
    quantidade          DECIMAL(14,3) NOT NULL,
    referencia_pedido   VARCHAR(60),
    data_criacao        TIMESTAMP NOT NULL,
    data_expiracao      TIMESTAMP NOT NULL,
    liberada            BOOLEAN NOT NULL DEFAULT FALSE,
    data_liberacao      TIMESTAMP,
    CONSTRAINT fk_reserva_estoque FOREIGN KEY (estoque_id) REFERENCES estoque (id)
);

CREATE INDEX ix_reserva_estoque_expiracao ON reserva_estoque (liberada, data_expiracao);
