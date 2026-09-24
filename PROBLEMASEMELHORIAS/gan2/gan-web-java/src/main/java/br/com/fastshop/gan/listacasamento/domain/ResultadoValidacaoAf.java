package br.com.fastshop.gan.listacasamento.domain;

/**
 * Resultado de {@code AutorizacaoFaturamentoService#validarParaAf} — equivalente a
 * {@code lstPodeAFDEV()} sem tipo de devolução. O legado não bloqueia a reemissão de AF quando já
 * existe uma confirmada: apenas pede confirmação, e a AF anterior é sobrescrita se o operador
 * confirmar (não há trava real).
 */
public record ResultadoValidacaoAf(boolean livre, boolean requerConfirmacaoDeSubstituicao, String mensagem) {

    public static ResultadoValidacaoAf criarLivre() {
        return new ResultadoValidacaoAf(true, false, null);
    }

    public static ResultadoValidacaoAf requerConfirmacao(String mensagem) {
        return new ResultadoValidacaoAf(true, true, mensagem);
    }
}
