package br.com.fastshop.gan.listacasamento.integracao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.listacasamento.domain.ItemListaCasamento;
import br.com.fastshop.gan.listacasamento.domain.ListaCasamento;
import br.com.fastshop.gan.listacasamento.integracao.domain.ResultadoCapturaAf;
import br.com.fastshop.gan.listacasamento.integracao.domain.SolicitacaoAfSite;
import br.com.fastshop.gan.listacasamento.integracao.repository.RegistroStatusAfRepository;
import br.com.fastshop.gan.listacasamento.service.EfetivacaoAfService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a ordem das três checagens de bloqueio de {@code CapturaAF()}, §3 da 11b. */
class CapturaAfServiceTest {

    private GravaStatusAfService gravaStatusAfService;
    private EfetivacaoAfService efetivacaoAfService;
    private VerificacaoEstoqueAfClient estoqueClient;
    private CapturaAfService service;
    private ListaCasamento lista;

    @BeforeEach
    void setUp() {
        RegistroStatusAfRepository repository = mock(RegistroStatusAfRepository.class);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        gravaStatusAfService = new GravaStatusAfService(repository);
        efetivacaoAfService = mock(EfetivacaoAfService.class);
        estoqueClient = mock(VerificacaoEstoqueAfClient.class);
        service = new CapturaAfService(gravaStatusAfService, efetivacaoAfService);
        lista = new ListaCasamento();
        lista.setCodigoSite("SITE-1");
    }

    private ItemListaCasamento item() {
        ItemListaCasamento item = new ItemListaCasamento();
        item.setId(1L);
        item.setCodigoProduto("PROD-1");
        return item;
    }

    private SolicitacaoAfSite solicitacao(boolean remessaAtiva) {
        return new SolicitacaoAfSite("SITE-1", "PROD-1", 1, "E", 999L, remessaAtiva);
    }

    @Test
    void notaFiscalDevolvidaBloqueiaComStatus9() {
        ItemListaCasamento item = item();
        item.setNotaFiscalDevolvida(555L);

        ResultadoCapturaAf resultado = service.processar(solicitacao(false), item, lista, estoqueClient, "01");

        assertThat(resultado.livreParaEfetivar()).isFalse();
        verify(efetivacaoAfService, times(0)).cancelarPelosNoivos(any());
    }

    @Test
    void remessaAtivaNaoCanceladaBloqueiaComStatus2SemChecarEstoque() {
        ItemListaCasamento item = item();
        item.setNotaFiscalRemessa(700L);

        ResultadoCapturaAf resultado = service.processar(solicitacao(true), item, lista, estoqueClient, "01");

        assertThat(resultado.livreParaEfetivar()).isFalse();
        verify(estoqueClient, times(0)).temEstoqueDisponivel(any(), any());
    }

    @Test
    void semEstoqueForcaCancelamentoPelosNoivosIndependenteDaOrigemOriginal() {
        when(estoqueClient.temEstoqueDisponivel("PROD-1", "01")).thenReturn(false);

        ResultadoCapturaAf resultado = service.processar(solicitacao(false), item(), lista, estoqueClient, "01");

        assertThat(resultado.livreParaEfetivar()).isFalse();
        verify(efetivacaoAfService, times(1)).cancelarPelosNoivos(any());
    }

    @Test
    void semBloqueiosELivreParaEfetivar() {
        when(estoqueClient.temEstoqueDisponivel("PROD-1", "01")).thenReturn(true);

        ResultadoCapturaAf resultado = service.processar(solicitacao(false), item(), lista, estoqueClient, "01");

        assertThat(resultado.livreParaEfetivar()).isTrue();
        assertThat(resultado.motivoBloqueio()).isNull();
    }
}
