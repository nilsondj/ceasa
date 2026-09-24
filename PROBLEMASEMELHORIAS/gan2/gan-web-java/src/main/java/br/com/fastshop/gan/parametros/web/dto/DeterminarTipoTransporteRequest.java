package br.com.fastshop.gan.parametros.web.dto;

public record DeterminarTipoTransporteRequest(boolean transportadoraDoPedidoEhFastShop,
                                                boolean transportadoraDoItemPreenchida,
                                                boolean transportadoraDoItemEncontradaEmEcidentcep,
                                                boolean transportadoraRetiradaEncontradaEmScadger) {
}
