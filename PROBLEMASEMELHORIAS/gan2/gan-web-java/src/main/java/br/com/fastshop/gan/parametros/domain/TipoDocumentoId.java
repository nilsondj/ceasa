package br.com.fastshop.gan.parametros.domain;

/**
 * Tipos de documento cobertos por esta primeira versão do gerador de identificadores —
 * equivalente ao {@code cTabela} do {@code Do Case} de {@code PegaId()} (`ganlib2.prg:10996-11884`).
 * Ver docs-claude/business-rules/08a-parametros-sparamto.md, seção "Status de migração por tipo
 * de documento".
 *
 * @param limite            valor máximo do contador antes de reiniciar (ou abortar)
 * @param comSerieRotacao   {@code true} somente para {@code NOTAFISCAL} — único tipo, dentre os
 *                          modelados aqui, cuja proximidade do limite dispara rotação automática
 *                          de série ({@code VerificaNovaSerieNF}) antes de reiniciar o contador
 * @param abortaAoInvesDeReiniciar {@code true} para {@code DOCINT} — no legado, overflow aborta a
 *                          emissão (ou consome do pool {@code FREMCONT} em filiais CD, não portado
 *                          aqui) em vez de reiniciar o contador em 1
 */
public enum TipoDocumentoId {
    NOTAFISCAL(999_998, true, false),
    NFSERVICO(999_999, false, false),
    /**
     * A Fase 2 documenta que o legado **não tem nenhuma proteção de overflow** para este tipo
     * (`PNF_B`, "incremento simples, sem rollover") — candidato a corrompimento de dado se o
     * contador ultrapassar a capacidade do campo. Ver correção deliberada em
     * {@code GeradorIdService}.
     */
    NFS2(999_998, false, false),
    DOCINT(999_999_999, false, true),
    NFCE(999_999, false, false),
    /**
     * Usado para {@code STIPDOC="XF"} (documento não fiscal) — equivalente ao case
     * {@code "DOCNAOFISCAL"} de {@code PegaId()}. A Fase 2 confirma o mesmo padrão dual
     * sequence-Oracle/contador-DBF, mas não confirma o campo exato de {@code SPARAMTO} nem se a
     * rotação de série se aplica (ver docs-claude/business-rules/02a-emissao-nfe-venda.md, seção
     * "Numeração de NF e série"); modelado aqui com o mesmo limite de {@link #NOTAFISCAL} e sem
     * rotação de série, por analogia — decisão de design a confirmar com o time fiscal.
     */
    DOCNAOFISCAL(999_998, false, false),
    /**
     * Usado para {@code STIPDOC="MF"} (movimento financeiro não fiscal) — equivalente ao case
     * {@code "MOVFIN_MF"} de {@code PegaId()}. Mesma ressalva de {@link #DOCNAOFISCAL}.
     */
    MOVFIN_MF(999_998, false, false);

    private final long limite;
    private final boolean comSerieRotacao;
    private final boolean abortaAoInvesDeReiniciar;

    TipoDocumentoId(long limite, boolean comSerieRotacao, boolean abortaAoInvesDeReiniciar) {
        this.limite = limite;
        this.comSerieRotacao = comSerieRotacao;
        this.abortaAoInvesDeReiniciar = abortaAoInvesDeReiniciar;
    }

    public long getLimite() {
        return limite;
    }

    public boolean isComSerieRotacao() {
        return comSerieRotacao;
    }

    public boolean isAbortaAoInvesDeReiniciar() {
        return abortaAoInvesDeReiniciar;
    }
}
