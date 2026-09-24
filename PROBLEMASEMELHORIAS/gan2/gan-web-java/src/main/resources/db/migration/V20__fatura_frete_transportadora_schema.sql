-- Extensão do módulo Preços/Frete/Parâmetros — sub-tema 08c (frete a pagar à transportadora).
-- Gerado a partir de docs-claude/business-rules/08c-frete-agendamento-entrega.md, seção 2 —
-- Fase 2. Só o núcleo de fatura/rateio/efetivação foi coberto; CT-e, TCTP/contabilização,
-- romaneio e Livro Fiscal ficam fora desta versão, ver README.

-- Corresponde a FRETES/TFRETES.
CREATE TABLE fatura_frete_transportadora (
    id                           BIGINT AUTO_INCREMENT PRIMARY KEY,
    empresa                      INT NOT NULL,
    filial                       VARCHAR(2) NOT NULL,
    codigo_transportadora        VARCHAR(6) NOT NULL,
    numero_fatura                BIGINT NOT NULL,
    serie                        VARCHAR(2) NOT NULL,
    tipo_frete                   VARCHAR(10),
    data_vencimento              DATE,
    data_emissao                 DATE,
    quantidade_conhecimentos     INT,
    valor_fatura                 DECIMAL(13,2),
    titulo_gerado                BOOLEAN NOT NULL DEFAULT FALSE,
    contabilizado                BOOLEAN NOT NULL DEFAULT FALSE,
    usuario                      VARCHAR(10)
);
CREATE UNIQUE INDEX idx_fatura_frete_chave
    ON fatura_frete_transportadora (empresa, filial, codigo_transportadora, numero_fatura, serie);
