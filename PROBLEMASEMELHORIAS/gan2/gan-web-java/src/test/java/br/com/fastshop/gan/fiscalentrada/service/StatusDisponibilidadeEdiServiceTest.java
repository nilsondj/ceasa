package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Valida a tabela de tradução de DSTATUS/EDIASPACK (cm_most_estoq.prg:754-769). */
class StatusDisponibilidadeEdiServiceTest {

    private final StatusDisponibilidadeEdiService service = new StatusDisponibilidadeEdiService();

    @Test
    void packZeroSobrepoeQualquerOutraRegra() {
        assertThat(service.texto(1, null, 0)).isEqualTo("Venda Bloqueada (Pack 0)");
        assertThat(service.texto(2, LocalDate.of(2026, 1, 10), 0)).isEqualTo("Venda Bloqueada (Pack 0)");
    }

    @Test
    void statusZeroOuMaiorQueTresEhNaoLiberado() {
        assertThat(service.texto(0, null, 5)).isEqualTo("Nao Liberado !!!");
        assertThat(service.texto(4, null, 5)).isEqualTo("Nao Liberado !!!");
    }

    @Test
    void statusUmEhLiberadaParaVenda() {
        assertThat(service.texto(1, null, 5)).isEqualTo("Liberada p/Venda");
    }

    @Test
    void statusDoisSemDataNegociadaEhVendaBloqueada() {
        assertThat(service.texto(2, null, 5)).isEqualTo("Venda Bloqueada");
    }

    @Test
    void statusDoisComDataNegociadaMostraPrevisaoComDiasPack() {
        assertThat(service.texto(2, LocalDate.of(2026, 1, 10), 5))
                .isEqualTo("Venda c/Previsao de Entrega para 2026-01-15");
    }

    @Test
    void statusTresEhQuantidadeLimitada() {
        assertThat(service.texto(3, null, 5)).isEqualTo("Quant.Limitada p/Venda");
    }
}
