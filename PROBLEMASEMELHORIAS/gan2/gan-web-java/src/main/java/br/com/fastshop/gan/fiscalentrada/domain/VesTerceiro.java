package br.com.fastshop.gan.fiscalentrada.domain;

/**
 * {@code ETERCMOV->VES} — Entrada/Saída de um movimento de estoque de terceiros
 * (consignação), do ponto de vista do <b>terceiro</b> (o consignante), não da Fast Shop. Ver
 * {@code SaldoTerceiroService} e
 * docs-claude/business-rules/10b-controle-st-nfse-piscofins-consignacao.md, seção 4.1.
 *
 * <p><b>Achado da Fase 2 confirmado por leitura direta do código de gravação</b>: este campo é o
 * <b>inverso</b> de {@code ECADMOV->TFUNC} (a convenção de sinal usada em todo o resto do
 * sistema para estoque próprio) — não a mesma convenção, como a Fase 1 supunha. Um documento que
 * <b>entra</b> no estoque da Fast Shop ({@code TFUNC="E"}, ex.: uma compra) é registrado aqui
 * como <b>saída</b> ({@link #SAIDA}) do estoque do terceiro — faz sentido do ponto de vista do
 * consignante (ele está perdendo mercadoria que a Fast Shop agora tem fisicamente), mas não é
 * intuitivo pelo nome do campo/convenção usual. Ver {@code SaldoTerceiroService#inverterDeTfunc}.
 */
public enum VesTerceiro {
    ENTRADA,
    SAIDA
}
