-- Extensão do módulo Integrações Externas/RH/Diversos — sub-tema 10c (EDADOSINP — campanha de
-- marketing vinculada a certificado de garantia/serviço estendido). Gerado a partir de
-- docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 4 — Fase 2.

-- Corresponde a EDADOSINP no legado. Campo MNSU renomeado para `certificado` (ver correção de
-- nomenclatura em CampanhaGarantia.java).
CREATE TABLE campanha_garantia (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    certificado         VARCHAR(20) NOT NULL,
    codigo_cliente      VARCHAR(20) NOT NULL,
    tipo_plano          VARCHAR(20),
    data_inicio         DATE NOT NULL,
    data_termino        DATE NOT NULL,
    status              VARCHAR(30) NOT NULL,
    marca               VARCHAR(60),
    modelo              VARCHAR(60),
    nota_fiscal         VARCHAR(10),
    data_hora_envio     TIMESTAMP
);
CREATE INDEX idx_campanha_garantia_certificado ON campanha_garantia (certificado);
CREATE INDEX idx_campanha_garantia_status_termino ON campanha_garantia (status, data_termino);
