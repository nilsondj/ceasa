-- Schema inicial do módulo Cadastros (perfil de desenvolvimento/teste, H2).
-- Gerado a partir de docs-claude/data-model/06-cadastros-cliente-fornecedor-geografia.md.
-- Para Oracle de produção, ver src/main/resources/db/migration-oracle (a criar quando o
-- ambiente Oracle real estiver disponível para validar tipos/precisões marcados como
-- [INFERÊNCIA] na Fase 1).

CREATE TABLE municipio_ibge (
    codigo  INTEGER PRIMARY KEY,
    nome    VARCHAR(120),
    uf      VARCHAR(2)
);

CREATE TABLE cidade (
    codigo          BIGINT PRIMARY KEY,
    nome            VARCHAR(120),
    uf              VARCHAR(2),
    codigo_ibge     INTEGER,
    aliquota_icms   DECIMAL(5,2),
    aliquota_iss    DECIMAL(5,2),
    CONSTRAINT fk_cidade_municipio_ibge FOREIGN KEY (codigo_ibge) REFERENCES municipio_ibge (codigo)
);

CREATE TABLE cep_endereco (
    cep             VARCHAR(8) PRIMARY KEY,
    tipo_logradouro VARCHAR(30),
    logradouro      VARCHAR(150),
    complemento     VARCHAR(100),
    bairro          VARCHAR(100),
    cidade_nome     VARCHAR(120),
    uf              VARCHAR(2),
    cidade_codigo   BIGINT,
    CONSTRAINT fk_cep_cidade FOREIGN KEY (cidade_codigo) REFERENCES cidade (codigo)
);

CREATE TABLE empresa (
    codigo                  INTEGER NOT NULL,
    filial                  VARCHAR(6) NOT NULL,
    nome                    VARCHAR(150),
    cnpj                    VARCHAR(18),
    inscricao_estadual      VARCHAR(20),
    inscricao_municipal     VARCHAR(20),
    logradouro              VARCHAR(150),
    numero                  VARCHAR(20),
    complemento             VARCHAR(100),
    bairro                  VARCHAR(100),
    cidade_descricao        VARCHAR(120),
    uf                      VARCHAR(2),
    cep                     VARCHAR(8),
    codigo_municipio_ibge   INTEGER,
    telefone                VARCHAR(20),
    email                   VARCHAR(150),
    centro_distribuicao     BOOLEAN NOT NULL DEFAULT FALSE,
    estoque_minimo          DECIMAL(14,2),
    PRIMARY KEY (codigo, filial)
);

CREATE TABLE usuario (
    codigo                          VARCHAR(20) PRIMARY KEY,
    nome_real                       VARCHAR(100),
    senha_hash                      VARCHAR(255) NOT NULL,
    grupo                           VARCHAR(30),
    cargo                           VARCHAR(60),
    cargo_rh_codigo                 INTEGER,
    cracha                          INTEGER,
    desligado                       BOOLEAN NOT NULL DEFAULT FALSE,
    email                           VARCHAR(150),
    empresa_codigo                  INTEGER,
    filial                          VARCHAR(6),
    data_ultimo_acesso              TIMESTAMP,
    data_ultima_alteracao_senha     DATE
);

CREATE TABLE historico_senha (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    usuario_codigo      VARCHAR(20) NOT NULL,
    senha_hash          VARCHAR(255) NOT NULL,
    data_alteracao      TIMESTAMP NOT NULL,
    CONSTRAINT fk_historico_senha_usuario FOREIGN KEY (usuario_codigo) REFERENCES usuario (codigo)
);

CREATE TABLE pessoa (
    codigo                  VARCHAR(20) PRIMARY KEY,
    nome                    VARCHAR(150) NOT NULL,
    nome_reduzido           VARCHAR(60),
    cpf_cnpj                VARCHAR(14) NOT NULL,
    tipo_pessoa             VARCHAR(10) NOT NULL,
    inscricao_estadual      VARCHAR(20),
    inscricao_municipal     VARCHAR(20),
    logradouro              VARCHAR(150),
    numero                  VARCHAR(20),
    complemento             VARCHAR(100),
    bairro                  VARCHAR(100),
    cep                     VARCHAR(8),
    cidade_codigo           BIGINT,
    telefone                VARCHAR(20),
    celular                 VARCHAR(20),
    email                   VARCHAR(150),
    limite_credito          DECIMAL(14,2),
    status_cadastro         VARCHAR(40) NOT NULL DEFAULT 'ATIVO',
    motivo_bloqueio         VARCHAR(250),
    vendedor_codigo         VARCHAR(20),
    data_cadastro           DATE NOT NULL,
    data_aprovacao          DATE,
    data_nascimento         DATE,
    usuario_cadastro        VARCHAR(20),
    versao                  BIGINT DEFAULT 0,
    CONSTRAINT fk_pessoa_cidade FOREIGN KEY (cidade_codigo) REFERENCES cidade (codigo),
    CONSTRAINT uq_pessoa_cpf_cnpj UNIQUE (cpf_cnpj)
);

CREATE INDEX ix_pessoa_nome ON pessoa (nome);
CREATE INDEX ix_historico_senha_usuario ON historico_senha (usuario_codigo, data_alteracao DESC);
