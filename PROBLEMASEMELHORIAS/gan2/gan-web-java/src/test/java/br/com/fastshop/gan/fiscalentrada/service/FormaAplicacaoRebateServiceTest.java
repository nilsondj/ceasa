package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalentrada.domain.FormaAplicacaoRebate;
import org.junit.jupiter.api.Test;

/** Valida a derivação de JCPG a partir de BFORM (gan_23f.prg:15941-15951). */
class FormaAplicacaoRebateServiceTest {

    private final FormaAplicacaoRebateService service = new FormaAplicacaoRebateService();

    @Test
    void mapeiaCadaFormaParaSuaCondicaoDePagamento() {
        assertThat(service.condicaoPagamentoNotaDebito(FormaAplicacaoRebate.DEPOSITO)).isEqualTo("01");
        assertThat(service.condicaoPagamentoNotaDebito(FormaAplicacaoRebate.APLICAVEL_DUPLICATA)).isEqualTo("02");
        assertThat(service.condicaoPagamentoNotaDebito(FormaAplicacaoRebate.PRODUTO_PEDIDO)).isEqualTo("04");
        assertThat(service.condicaoPagamentoNotaDebito(FormaAplicacaoRebate.NF_SERVICO)).isEqualTo("05");
    }
}
