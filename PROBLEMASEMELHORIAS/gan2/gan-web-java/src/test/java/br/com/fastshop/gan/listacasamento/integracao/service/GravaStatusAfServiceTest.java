package br.com.fastshop.gan.listacasamento.integracao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.listacasamento.domain.ItemListaCasamento;
import br.com.fastshop.gan.listacasamento.domain.ListaCasamento;
import br.com.fastshop.gan.listacasamento.integracao.domain.RegistroStatusAf;
import br.com.fastshop.gan.listacasamento.integracao.domain.StatusEventoAf;
import br.com.fastshop.gan.listacasamento.integracao.repository.RegistroStatusAfRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida {@code GravaStatusAF()}: snapshot explícito do item/lista, nunca de estado "posicionado". */
class GravaStatusAfServiceTest {

    private RegistroStatusAfRepository repository;
    private GravaStatusAfService service;

    @BeforeEach
    void setUp() {
        repository = mock(RegistroStatusAfRepository.class);
        service = new GravaStatusAfService(repository);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void registrarCopiaEstadoDoItemELista() {
        ListaCasamento lista = new ListaCasamento();
        lista.setCodigoSite("SITE-1");

        ItemListaCasamento item = new ItemListaCasamento();
        item.setId(10L);
        item.setCodigoProduto("PROD-1");
        item.setSequencia(2);
        item.setPedidoVenda(500L);
        item.setNotaFiscalVenda(700L);
        item.setAf(900L);

        RegistroStatusAf registro = service.registrar(item, lista, StatusEventoAf.CONFIRMADA);

        assertThat(registro.getItemListaId()).isEqualTo(10L);
        assertThat(registro.getCodigoListaSite()).isEqualTo("SITE-1");
        assertThat(registro.getCodigoProdutoSite()).isEqualTo("PROD-1");
        assertThat(registro.getSequencia()).isEqualTo(2);
        assertThat(registro.getStatus()).isEqualTo(StatusEventoAf.CONFIRMADA);
        assertThat(registro.getCodigoPedidoGan()).isEqualTo(500L);
        assertThat(registro.getCodigoNfVenda()).isEqualTo(700L);
        assertThat(registro.getAf()).isEqualTo(900L);
        assertThat(registro.isEnviado()).isFalse();
        assertThat(registro.getDataCriacao()).isNotNull();
    }
}
