package br.com.fastshop.gan.fiscalentrada.domain;

/**
 * Resultado de {@code DuplicidadeNotaEntradaService#classificar} — os dois níveis de severidade
 * de {@code Reg_NF_Estoq} (`ganlib1.prg:75739-75760`) ao encontrar uma NF já lançada para o mesmo
 * fornecedor.
 */
public enum ClassificacaoDuplicidadeEntrada {
    /** Nenhuma nota conflitante encontrada. */
    OK,
    /** Mesmo fornecedor, não cancelada, série diferente — permite prosseguir com aviso. */
    AVISO,
    /** Mesmo fornecedor, não cancelada, mesma série (e mesmo CFOP quando a régua exige) — bloqueio hard. */
    BLOQUEADO
}
