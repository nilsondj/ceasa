package br.com.fastshop.gan.fiscalsaida.domain;

/**
 * {@code FR_NFE->STATUS} — vocabulário confirmado em `GravaFR_Nfe()` e no Monitor NFe. Ver
 * docs-claude/business-rules/02c-sefaz-cancelamento-monitoramento.md, seção "Vocabulário de
 * status".
 */
public enum StatusFrNfe {
    AGUARDANDO_RETORNO(0),
    AUTORIZADA(1),
    REJEITADA(2),
    DENEGADA(3),
    CANCELADA(4),
    INUTILIZADA(5),
    CONTINGENCIA(6),
    /** Bloqueia envio à SEFAZ até a captura do IMEI — projeto "CheckOut Fase 3". */
    PENDENTE_CAPTURA_IMEI(7),
    /** Exclusivo NFC-e — PPM00218. */
    CANCELAMENTO_POR_SUBSTITUICAO(8);

    private final int codigoLegado;

    StatusFrNfe(int codigoLegado) {
        this.codigoLegado = codigoLegado;
    }

    public int getCodigoLegado() {
        return codigoLegado;
    }
}
