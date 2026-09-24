package br.com.fastshop.gan.parametros.precotabela.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.comissoes.service.ReguaService;
import br.com.fastshop.gan.parametros.precotabela.domain.TabelaPrecoItem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida o nivelamento de garantia/instalação entre tabelas, equivalente a {@code rot_dir.prg}, itens 2-3. */
class NivelamentoGarantiaInstalacaoServiceTest {

    private ReguaService regua;
    private NivelamentoGarantiaInstalacaoService service;

    @BeforeEach
    void setUp() {
        regua = mock(ReguaService.class);
        service = new NivelamentoGarantiaInstalacaoService(regua);
    }

    @Test
    void tabelaComEncargoNaoEhElegivelParaGarantia() {
        when(regua.contemValor("_encarg", "62")).thenReturn(true);

        assertThat(service.tabelaElegivelParaGarantia("62")).isFalse();
    }

    @Test
    void tabela82NaoEhElegivelParaGarantiaMesmoForaDaEncarg() {
        when(regua.contemValor("_encarg", "82")).thenReturn(false);

        assertThat(service.tabelaElegivelParaGarantia("82")).isFalse();
    }

    @Test
    void tabelaForaDaEncargENaoTabela82EhElegivel() {
        when(regua.contemValor("_encarg", "96")).thenReturn(false);

        assertThat(service.tabelaElegivelParaGarantia("96")).isTrue();
    }

    @Test
    void instalacaoNaoTemFiltroDeTabela() {
        assertThat(service.tabelaElegivelParaInstalacao("62")).isTrue();
    }

    @Test
    void produtoDeInstalacaoReconhecidoPorPrefixoGiOuGt() {
        assertThat(service.ehProdutoDeInstalacao("GI0001")).isTrue();
        assertThat(service.ehProdutoDeInstalacao("GT0001")).isTrue();
        assertThat(service.ehProdutoDeInstalacao("XX0001")).isFalse();
    }

    @Test
    void criarLinhaEmBrancoSoPreencheAuditoria() {
        TabelaPrecoItem linha = service.criarLinhaEmBranco("96", "GI0001", "job.rotdir");

        assertThat(linha.getBnum()).isEqualTo("96");
        assertThat(linha.getBfilial()).isEqualTo("00");
        assertThat(linha.getBcod()).isEqualTo("GI0001");
        assertThat(linha.getUsuarioUltimaAlteracao()).isEqualTo("job.rotdir");
        assertThat(linha.getPrecoEtiqueta()).isNull();
        assertThat(linha.getDataUltimaAlteracao()).isNotNull();
    }
}
