package br.com.fastshop.gan.listacasamento.integracao.domain;

/**
 * Resultado de {@code CapturaAfService#processar} — equivalente às três checagens de bloqueio de
 * {@code CapturaAF()} (`internet.prg:5450-5504`) antes de chamar {@code EfetivarAF}. Ver
 * docs-claude/business-rules/11b-lista-casamento-integracao-site-servicos.md, seção 3, passos 4-5.
 *
 * <p>{@link #livreParaEfetivar()} indica que nenhuma das três condições de bloqueio se aplicou — o
 * chamador deve prosseguir para {@code EfetivacaoAfService#efetivar} com o {@code origem} original da
 * solicitação. Nos demais casos, o evento de status já foi gravado em {@code LSTSTATUS} por este
 * serviço e nenhuma ação adicional é necessária.
 */
public record ResultadoCapturaAf(boolean livreParaEfetivar, String motivoBloqueio) {

    public static ResultadoCapturaAf criarLivreParaEfetivar() {
        return new ResultadoCapturaAf(true, null);
    }

    public static ResultadoCapturaAf bloqueado(String motivo) {
        return new ResultadoCapturaAf(false, motivo);
    }
}
