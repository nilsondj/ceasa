package br.com.fastshop.gan.diversos.correio.domain;

import java.math.BigDecimal;

/** Uma NF do romaneio pendente de vínculo com um objeto postal disponível. */
public record ItemReservaPostal(String tipo, Long numeroDocumento, String serie, BigDecimal peso, BigDecimal valor) {
}
