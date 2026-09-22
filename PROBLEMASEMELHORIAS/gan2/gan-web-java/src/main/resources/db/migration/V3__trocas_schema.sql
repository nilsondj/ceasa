-- Schema do módulo Trocas e Devoluções (perfil de desenvolvimento/teste, H2).
-- Gerado a partir de docs-claude/data-model/03-trocas-devolucoes-garantias.md e
-- docs-claude/business-rules/04a-nucleo-fluxo-trocas.md (Fase 2, módulo Trocas e Devoluções).

CREATE TABLE troca (
    id                              BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa_codigo                  INTEGER NOT NULL,
    empresa_filial                  VARCHAR(6) NOT NULL,
    nf_origem_numero                VARCHAR(10) NOT NULL,
    nf_origem_serie                 VARCHAR(4) NOT NULL,
    nf_origem_filial                VARCHAR(6) NOT NULL,
    nf_origem_data_emissao          DATE,
    nf_origem_data_expedicao        DATE,
    nf_origem_data_entrega          DATE,
    codigo_cliente                  VARCHAR(10),
    tipo                            VARCHAR(20) NOT NULL,
    subtipo                         VARCHAR(50) NOT NULL,
    motivo_codigo                   INTEGER,
    ocorrencia_codigo                VARCHAR(4),
    status                          VARCHAR(30) NOT NULL DEFAULT 'EM_PROCESSO',
    motivo_bloqueio                 VARCHAR(250),
    lacrado                         BOOLEAN,
    embalagem_completa              BOOLEAN,
    completo                        BOOLEAN,
    avariado                        BOOLEAN,
    usado                           BOOLEAN,
    defeito_funcional               BOOLEAN,
    autorizacao_fabricante          BOOLEAN NOT NULL DEFAULT FALSE,
    protocolo_autorizacao_fabricante VARCHAR(40),
    valor_credito                   DECIMAL(14,2),
    justificativa_valor_credito     VARCHAR(250),
    aprovado_por                    VARCHAR(30),
    data_aprovacao                  TIMESTAMP,
    processo_finalizado             BOOLEAN NOT NULL DEFAULT FALSE,
    nota_fiscal_fba                 BOOLEAN NOT NULL DEFAULT FALSE,
    vendedor                        VARCHAR(10),
    data_abertura                   TIMESTAMP NOT NULL,
    data_ultima_alteracao           TIMESTAMP,
    versao                          BIGINT DEFAULT 0,
    CONSTRAINT fk_troca_empresa FOREIGN KEY (empresa_codigo, empresa_filial) REFERENCES empresa (codigo, filial)
);

CREATE TABLE troca_item (
    id                          BIGINT AUTO_INCREMENT PRIMARY KEY,
    troca_id                    BIGINT NOT NULL,
    codigo_produto_original     VARCHAR(14) NOT NULL,
    valor_unitario_original     DECIMAL(14,2),
    codigo_produto_devolucao    VARCHAR(14),
    valor_unitario_devolucao    DECIMAL(14,2),
    quantidade                  DECIMAL(9,3) NOT NULL,
    CONSTRAINT fk_troca_item_troca FOREIGN KEY (troca_id) REFERENCES troca (id)
);

CREATE TABLE troca_numero_serie (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    troca_id            BIGINT NOT NULL,
    codigo_produto      VARCHAR(14) NOT NULL,
    numero_serie        VARCHAR(40) NOT NULL,
    usuario             VARCHAR(20),
    data_captura        TIMESTAMP,
    CONSTRAINT fk_troca_serie_troca FOREIGN KEY (troca_id) REFERENCES troca (id)
);

-- Espelha o índice global DCODPRO+DNRSERIE do legado (checagem de duplicidade entre fichas
-- diferentes ainda não finalizadas) — ver NumeroSerieTrocaRepository.existsAtivoEmOutraFicha.
CREATE INDEX ix_troca_numero_serie_produto_serie ON troca_numero_serie (codigo_produto, numero_serie);

CREATE TABLE ordem_coleta (
    id                      BIGINT AUTO_INCREMENT PRIMARY KEY,
    troca_id                BIGINT NOT NULL,
    cliente                 VARCHAR(10),
    endereco_coleta         VARCHAR(250),
    transportadora          VARCHAR(60),
    frota_propria           BOOLEAN NOT NULL DEFAULT FALSE,
    data_geracao            TIMESTAMP NOT NULL,
    cancelada               BOOLEAN NOT NULL DEFAULT FALSE,
    data_cancelamento       TIMESTAMP,
    usuario_cancelamento    VARCHAR(20),
    vinculo_credito         VARCHAR(40),
    CONSTRAINT fk_ordem_coleta_troca FOREIGN KEY (troca_id) REFERENCES troca (id)
);

CREATE TABLE devolucao_parcial (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    nf_venda_numero     VARCHAR(10) NOT NULL,
    nf_venda_serie      VARCHAR(4) NOT NULL,
    nf_venda_filial     VARCHAR(6) NOT NULL,
    codigo_produto      VARCHAR(14) NOT NULL,
    quantidade          DECIMAL(9,3) NOT NULL,
    data_devolucao      TIMESTAMP NOT NULL,
    troca_id            BIGINT,
    CONSTRAINT fk_devolucao_parcial_troca FOREIGN KEY (troca_id) REFERENCES troca (id)
);

-- Equivalente ao padrão de consulta de verif_s2() no legado: soma de devoluções já
-- registradas por NF de venda + produto, usada para calcular o saldo ainda disponível.
CREATE INDEX ix_devolucao_parcial_nf_produto ON devolucao_parcial (nf_venda_numero, nf_venda_serie, nf_venda_filial, codigo_produto);
