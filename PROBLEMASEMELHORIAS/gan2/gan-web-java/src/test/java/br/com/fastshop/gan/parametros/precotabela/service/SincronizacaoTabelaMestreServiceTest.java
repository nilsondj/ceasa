package br.com.fastshop.gan.parametros.precotabela.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.parametros.precotabela.domain.ContextoRecalculoPreco;
import br.com.fastshop.gan.parametros.precotabela.domain.TabelaPrecoItem;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a sincronização 96->92 e a réplica para 71/58/FI/PS, equivalente a {@code confmatpr.prg}. */
class SincronizacaoTabelaMestreServiceTest {

    private SincronizacaoTabelaMestreService service;

    @BeforeEach
    void setUp() {
        service = new SincronizacaoTabelaMestreService(new RecalculoPrecoService());
    }

    private TabelaPrecoItem mestre96() {
        TabelaPrecoItem item = new TabelaPrecoItem();
        item.setBnum("96");
        item.setBfilial("00");
        item.setBcod("PROD1");
        item.setPrecoEtiqueta(new BigDecimal("200"));
        item.setVigenciaInicio(LocalDate.of(2026, 1, 1));
        return item;
    }

    private ContextoRecalculoPreco ctx() {
        return new ContextoRecalculoPreco(new BigDecimal("100"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, null, 2, false, false, "user1");
    }

    @Test
    void semRegistroDe92CriaEReplicaParaAsQuatroTabelas() {
        List<TabelaPrecoItem> resultado = service.sincronizarProduto(mestre96(), Optional.empty(), bnum -> ctx());

        assertThat(resultado).hasSize(5);
        assertThat(resultado.get(0).getBnum()).isEqualTo("92");
        assertThat(resultado.stream().map(TabelaPrecoItem::getBnum))
                .containsExactlyInAnyOrder("92", "71", "58", "FI", "PS");
    }

    @Test
    void semDivergenciaNosCamposGatilhoNaoAlteraNada() {
        TabelaPrecoItem mestre = mestre96();
        TabelaPrecoItem existente92 = new TabelaPrecoItem();
        existente92.setBnum("92");
        existente92.setBfilial("00");
        existente92.setBcod("PROD1");
        existente92.setPrecoEtiqueta(mestre.getPrecoEtiqueta());
        existente92.setVigenciaInicio(mestre.getVigenciaInicio());

        List<TabelaPrecoItem> resultado = service.sincronizarProduto(mestre, Optional.of(existente92), bnum -> ctx());

        assertThat(resultado).isEmpty();
    }

    @Test
    void divergenciaDePrecoDisparaAtualizacaoEReplicacao() {
        TabelaPrecoItem mestre = mestre96();
        TabelaPrecoItem existente92 = new TabelaPrecoItem();
        existente92.setBnum("92");
        existente92.setBfilial("00");
        existente92.setBcod("PROD1");
        existente92.setPrecoEtiqueta(new BigDecimal("150"));

        List<TabelaPrecoItem> resultado = service.sincronizarProduto(mestre, Optional.of(existente92), bnum -> ctx());

        assertThat(resultado).hasSize(5);
        assertThat(existente92.getPrecoEtiqueta()).isEqualByComparingTo("200");
    }
}
