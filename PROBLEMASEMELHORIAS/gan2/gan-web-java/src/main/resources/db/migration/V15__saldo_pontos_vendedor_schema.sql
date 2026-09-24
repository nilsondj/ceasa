-- Extensão do módulo Integrações Externas/RH/Diversos — sub-tema 10d (RH — pontos de campanha do
-- vendedor). Gerado a partir de
-- docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md, seção 2 — Fase 2.

-- Corresponde ao extrato de pontos de campanha (Match Point/Sony/Clube) em RHVEND. Consolida os 5
-- campos de ganho (HPGANHO/HPCLUBELG/HPSONY/HPGNATAL/HPPONTOS) e os 4 de uso
-- (HPUSADO/HPUS_NATAL/HPUS_VR/HPBXMANUAL) em dois totais (ver Javadoc de SaldoPontosVendedor).
CREATE TABLE saldo_pontos_vendedor (
    codigo_vendedor     VARCHAR(20) PRIMARY KEY,
    total_ganho         DECIMAL(14,2) NOT NULL DEFAULT 0,
    total_usado         DECIMAL(14,2) NOT NULL DEFAULT 0,
    versao              BIGINT NOT NULL DEFAULT 0
);
