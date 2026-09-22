package br.com.fastshop.gan.trocas.service;

import br.com.fastshop.gan.trocas.domain.StatusFicha;

/**
 * Resultado de {@code RegraElegibilidadeService#avaliar} — o novo {@link StatusFicha} da
 * ficha e, quando bloqueada, o motivo textual (equivalente a {@code RFLAGDET} no legado).
 */
public record ResultadoElegibilidade(StatusFicha status, String motivoBloqueio) {

    public boolean bloqueado() {
        return status == StatusFicha.BLOQUEADA;
    }
}
