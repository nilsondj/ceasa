-- Schema do módulo Vendas/PDV/Comissões — primeira versão, escopo restrito ao motor de
-- comissionamento (perfil de desenvolvimento/teste, H2). Gerado a partir de
-- docs-claude/business-rules/05b-comissao-regua-extrato.md — Fase 2, módulo Vendas/PDV/Comissões.

-- Corresponde a GANREGUA no legado — mecanismo transversal de parâmetros chave/lista-de-valores.
CREATE TABLE regua_valor (
    id      BIGINT AUTO_INCREMENT PRIMARY KEY,
    chave   VARCHAR(20) NOT NULL,
    valor   VARCHAR(255) NOT NULL
);
CREATE INDEX idx_regua_valor_chave ON regua_valor (chave);

-- Corresponde a COMISSAO_MISTA_PERCENTUAL no legado — percentual por categoria de item vigente
-- num intervalo de datas, mais o percentual do acréscimo por faturamento acima do teto.
CREATE TABLE vigencia_comissao_mista (
    id                          BIGINT AUTO_INCREMENT PRIMARY KEY,
    data_inicio                 DATE NOT NULL,
    data_fim                    DATE,
    percentual_acessorio        DECIMAL(7,4) NOT NULL,
    percentual_produto          DECIMAL(7,4) NOT NULL,
    percentual_servico          DECIMAL(7,4) NOT NULL,
    percentual_habilitacao      DECIMAL(7,4) NOT NULL,
    percentual_excedente_teto   DECIMAL(7,4) NOT NULL
);
CREATE INDEX idx_vigencia_comissao_mista_periodo ON vigencia_comissao_mista (data_inicio, data_fim);
