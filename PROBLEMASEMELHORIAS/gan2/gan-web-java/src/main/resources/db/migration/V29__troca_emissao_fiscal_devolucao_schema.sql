-- Suporte à emissão fiscal real da NF de devolução/entrada (EmissaoFiscalDevolucaoService),
-- usando os módulos Fiscal Saída (decisão de contribuinte) e Fiscal Entrada (NotaFiscalEntrada)
-- agora disponíveis. Ver "Próximos passos sugeridos" no README, item específico do módulo Trocas.

ALTER TABLE troca ADD COLUMN tipo_documento_origem VARCHAR(4);
ALTER TABLE troca ADD COLUMN nota_fiscal_entrada_id BIGINT;
