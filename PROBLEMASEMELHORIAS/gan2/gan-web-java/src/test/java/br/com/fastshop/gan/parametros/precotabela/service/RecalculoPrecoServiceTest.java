package br.com.fastshop.gan.parametros.precotabela.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.parametros.precotabela.domain.ContextoRecalculoPreco;
import br.com.fastshop.gan.parametros.precotabela.domain.ResultadoRecalculoPreco;
import br.com.fastshop.gan.parametros.precotabela.domain.TabelaPrecoItem;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida o motor de recálculo equivalente a {@code rtabelaE}. */
class RecalculoPrecoServiceTest {

    private RecalculoPrecoService service;

    @BeforeEach
    void setUp() {
        service = new RecalculoPrecoService();
    }

    private TabelaPrecoItem item(String bfilial, BigDecimal precoAtual) {
        TabelaPrecoItem item = new TabelaPrecoItem();
        item.setBnum("92");
        item.setBfilial(bfilial);
        item.setBcod("PROD1");
        item.setPrecoEtiqueta(precoAtual);
        return item;
    }

    private ContextoRecalculoPreco contextoBasico(int nProc, boolean tabelaDeLoja, boolean lote) {
        return new ContextoRecalculoPreco(new BigDecimal("100"), new BigDecimal("1"), BigDecimal.ZERO,
                new BigDecimal("1.65"), new BigDecimal("7.6"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("10"), BigDecimal.ZERO, BigDecimal.ZERO, null, nProc, tabelaDeLoja, lote, "user1");
    }

    @Test
    void bpreco2EhIdentidadeDeBpreco1ReplicandoOBugConhecido() {
        TabelaPrecoItem item = item("00", new BigDecimal("200"));

        service.recalcular(item, contextoBasico(1, false, false));

        assertThat(item.getPrecoParcela2()).isEqualByComparingTo(item.getPrecoEtiqueta());
    }

    @Test
    void nProc2RecalculaSoQuandoPrecoAtualMenorQueCalculadoEForaDeLoja() {
        TabelaPrecoItem itemBarato = item("00", new BigDecimal("1"));
        service.recalcular(itemBarato, contextoBasico(2, false, false));
        assertThat(itemBarato.getPrecoEtiqueta()).isGreaterThan(BigDecimal.ONE);

        TabelaPrecoItem itemLoja = item("00", new BigDecimal("1"));
        service.recalcular(itemLoja, contextoBasico(2, true, false));
        assertThat(itemLoja.getPrecoEtiqueta()).isEqualByComparingTo("1");
    }

    @Test
    void nProc3RecalculaQuandoZeradoOuEmLote() {
        TabelaPrecoItem itemZerado = item("00", BigDecimal.ZERO);
        service.recalcular(itemZerado, contextoBasico(3, false, false));
        assertThat(itemZerado.getPrecoEtiqueta()).isGreaterThan(BigDecimal.ZERO);
    }

    @Test
    void aprovacaoAutomaticaQuandoMargemCobreLimiar() {
        TabelaPrecoItem item = item("00", new BigDecimal("500"));

        service.recalcular(item, contextoBasico(1, false, false));

        assertThat(item.getAprovacao()).isEqualTo("AUTOMATICO");
    }

    @Test
    void servicoSempreAutoAprovado() {
        TabelaPrecoItem item = item("00", new BigDecimal("500"));
        item.setServico(true);

        service.recalcular(item, contextoBasico(1, false, false));

        assertThat(item.getAprovacao()).isEqualTo("ok");
    }

    @Test
    void pisoFiliais75e76NuncaFicaAbaixoDoCustoAjustadoPorJuros() {
        TabelaPrecoItem item = item("75", new BigDecimal("1"));
        ContextoRecalculoPreco ctx = new ContextoRecalculoPreco(new BigDecimal("100"), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("10"), null, 1, false, false, "user1");

        service.recalcular(item, ctx);

        assertThat(item.getPrecoEtiqueta()).isGreaterThanOrEqualTo(new BigDecimal("110"));
    }

    @Test
    void precoNegativoResultaEmExclusao() {
        TabelaPrecoItem item = item("00", new BigDecimal("-50"));
        ContextoRecalculoPreco ctx = new ContextoRecalculoPreco(new BigDecimal("100"), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, null, 1, false, false, "user1");

        ResultadoRecalculoPreco resultado = service.recalcular(item, ctx);

        assertThat(resultado.deveSerExcluido()).isTrue();
    }
}
