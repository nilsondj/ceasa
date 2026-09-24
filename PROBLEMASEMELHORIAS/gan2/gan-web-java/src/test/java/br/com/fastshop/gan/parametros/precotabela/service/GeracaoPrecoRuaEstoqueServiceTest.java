package br.com.fastshop.gan.parametros.precotabela.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.parametros.precotabela.domain.RuaEstoque;
import br.com.fastshop.gan.parametros.precotabela.domain.TabelaPrecoItem;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a criação/expurgo de preço nas ruas de estoque (75/76/77), equivalente a {@code gertb_mp.prg}. */
class GeracaoPrecoRuaEstoqueServiceTest {

    private GeracaoPrecoRuaEstoqueService service;

    @BeforeEach
    void setUp() {
        service = new GeracaoPrecoRuaEstoqueService();
    }

    @Test
    void criarPrecoRuaHerdaPrecoDaFilialPadraoSemRecalcular() {
        TabelaPrecoItem filial00 = new TabelaPrecoItem();
        filial00.setBnum("96");
        filial00.setBfilial("00");
        filial00.setBcod("PROD1");
        filial00.setPrecoEtiqueta(new BigDecimal("199.90"));

        TabelaPrecoItem copia = service.criarPrecoRua(filial00, RuaEstoque.P);

        assertThat(copia.getBfilial()).isEqualTo("75");
        assertThat(copia.getBnum()).isEqualTo("96");
        assertThat(copia.getBcod()).isEqualTo("PROD1");
        assertThat(copia.getPrecoEtiqueta()).isEqualByComparingTo("199.90");
    }

    @Test
    void naoExpurgaQuandoHaSaldoFisico() {
        TabelaPrecoItem item = new TabelaPrecoItem();
        item.setDataUltimaAlteracao(LocalDateTime.now().minusDays(30));

        assertThat(service.deveExpurgar(item, LocalDate.now(), true)).isFalse();
    }

    @Test
    void naoExpurgaQuandoAlteracaoRecente() {
        TabelaPrecoItem item = new TabelaPrecoItem();
        item.setDataUltimaAlteracao(LocalDateTime.now().minusDays(2));

        assertThat(service.deveExpurgar(item, LocalDate.now(), false)).isFalse();
    }

    @Test
    void expurgaQuandoSemSaldoEAlteracaoAntiga() {
        TabelaPrecoItem item = new TabelaPrecoItem();
        item.setDataUltimaAlteracao(LocalDateTime.now().minusDays(7));

        assertThat(service.deveExpurgar(item, LocalDate.now(), false)).isTrue();
    }
}
