package br.com.fastshop.gan.estoque.domain;

/**
 * Equivalente ao parâmetro {@code MFUNC} de {@code ATUAL_STOCK()} no legado
 * (`ganlib1.prg:4083-4546`) — ver docs-claude/business-rules/03a-movimentacao-fisica-estoque.md.
 *
 * <p><b>Mudança deliberada em relação ao legado:</b> no GAN, {@code MFUNC} vinha de
 * {@code ECADMOV.TFUNC} e, quando vazio, o código assumia silenciosamente {@code "S"} (saída) —
 * achado 🔴 da Fase 2 ("função central de estoque com default perigoso"). Aqui não existe
 * valor default: o chamador é obrigado a informar um {@link TipoMovimento} explícito
 * (é {@code enum}, não pode ser nulo/vazio sem o compilador reclamar), e
 * {@link br.com.fastshop.gan.estoque.service.MovimentoEstoqueService} rejeita explicitamente
 * qualquer tentativa de passar {@code null}.
 */
public enum TipoMovimento {
    ENTRADA(true),
    SAIDA(false),
    TRANSFERENCIA_ENTRADA(true),
    TRANSFERENCIA_SAIDA(false),
    AJUSTE_ENTRADA(true),
    AJUSTE_SAIDA(false);

    private final boolean incrementaSaldo;

    TipoMovimento(boolean incrementaSaldo) {
        this.incrementaSaldo = incrementaSaldo;
    }

    public boolean incrementaSaldo() {
        return incrementaSaldo;
    }

    /** Só movimentos de entrada real de mercadoria recalculam o custo médio — ajustes e
     *  transferências (que só deslocam saldo já custeado) não. */
    public boolean afetaCustoMedio() {
        return this == ENTRADA;
    }
}
