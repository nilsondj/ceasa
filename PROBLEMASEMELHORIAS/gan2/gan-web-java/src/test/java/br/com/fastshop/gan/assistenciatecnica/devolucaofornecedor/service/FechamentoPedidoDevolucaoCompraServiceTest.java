package br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.PedidoDevolucaoCompra;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.VinculoFichaPedidoDevolucao;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.repository.VinculoFichaPedidoDevolucaoRepository;
import br.com.fastshop.gan.assistenciatecnica.domain.EventoFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import br.com.fastshop.gan.assistenciatecnica.domain.StatusFicha;
import br.com.fastshop.gan.assistenciatecnica.repository.FichaTecnicaRepository;
import br.com.fastshop.gan.assistenciatecnica.service.ArquivamentoFichaService;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida o fechamento do PDC: precedência de SFICHATEC, append truncado ao texto de defeito, arquivamento. */
class FechamentoPedidoDevolucaoCompraServiceTest {

    private VinculoFichaPedidoDevolucaoRepository vinculoRepository;
    private FichaTecnicaRepository fichaTecnicaRepository;
    private ArquivamentoFichaService arquivamentoFichaService;
    private FechamentoPedidoDevolucaoCompraService service;

    @BeforeEach
    void setUp() {
        vinculoRepository = mock(VinculoFichaPedidoDevolucaoRepository.class);
        fichaTecnicaRepository = mock(FichaTecnicaRepository.class);
        arquivamentoFichaService = mock(ArquivamentoFichaService.class);
        service = new FechamentoPedidoDevolucaoCompraService(vinculoRepository, fichaTecnicaRepository, arquivamentoFichaService);
    }

    private PedidoDevolucaoCompra pedido() {
        PedidoDevolucaoCompra pedido = new PedidoDevolucaoCompra();
        pedido.setId(1L);
        return pedido;
    }

    @Test
    void pedidoJaFechadoLancaExcecao() {
        PedidoDevolucaoCompra pedido = pedido();
        pedido.setFechado(true);

        assertThatThrownBy(() -> service.fechar(pedido, 100L, "1", "DC", EventoFicha.DEVOLUCAO_COMPRA, "user1"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void fechaPedidoEGravaNumeroSerieData() {
        PedidoDevolucaoCompra pedido = pedido();
        when(vinculoRepository.findByPedidoId(1L)).thenReturn(List.of());

        service.fechar(pedido, 100L, "1", "DC", EventoFicha.DEVOLUCAO_COMPRA, "user1");

        assertThat(pedido.isFechado()).isTrue();
        assertThat(pedido.getNumeroNotaFiscal()).isEqualTo(100L);
        assertThat(pedido.getSerieNotaFiscal()).isEqualTo("1");
        assertThat(pedido.getDataFechamento()).isNotNull();
    }

    @Test
    void sfichatecLegadoTemPrecedenciaSobrePdevfichat() {
        PedidoDevolucaoCompra pedido = pedido();
        pedido.setFichaTecnicaUnicaLegado(77L);
        FichaTecnica ficha = new FichaTecnica();
        when(fichaTecnicaRepository.findById(77L)).thenReturn(Optional.of(ficha));

        service.fechar(pedido, 100L, "1", "DC", EventoFicha.DEVOLUCAO_COMPRA, "user1");

        verify(arquivamentoFichaService).arquivar(eq(ficha), eq(EventoFicha.DEVOLUCAO_COMPRA), eq(StatusFicha.ENCERRADA), any(), eq("user1"));
        verify(vinculoRepository, org.mockito.Mockito.never()).findByPedidoId(any());
    }

    @Test
    void semSfichatecUsaPdevfichatEFechaTodasAsFichasVinculadas() {
        PedidoDevolucaoCompra pedido = pedido();
        FichaTecnica ficha1 = new FichaTecnica();
        FichaTecnica ficha2 = new FichaTecnica();
        when(vinculoRepository.findByPedidoId(1L)).thenReturn(
                List.of(new VinculoFichaPedidoDevolucao(1L, 10L), new VinculoFichaPedidoDevolucao(1L, 20L)));
        when(fichaTecnicaRepository.findById(10L)).thenReturn(Optional.of(ficha1));
        when(fichaTecnicaRepository.findById(20L)).thenReturn(Optional.of(ficha2));

        service.fechar(pedido, 100L, "1", "DC", EventoFicha.DEVOLUCAO_COMPRA, "user1");

        verify(arquivamentoFichaService).arquivar(eq(ficha1), any(), eq(StatusFicha.ENCERRADA), any(), eq("user1"));
        verify(arquivamentoFichaService).arquivar(eq(ficha2), any(), eq(StatusFicha.ENCERRADA), any(), eq("user1"));
    }

    @Test
    void textoDeDefeitoLongoEhTruncadoPara36CaracteresAntesDoAppend() {
        PedidoDevolucaoCompra pedido = pedido();
        pedido.setFichaTecnicaUnicaLegado(1L);
        FichaTecnica ficha = new FichaTecnica();
        ficha.setTextoDefeito("Este texto de defeito tem mais de trinta e seis caracteres de comprimento");
        when(fichaTecnicaRepository.findById(1L)).thenReturn(Optional.of(ficha));

        service.fechar(pedido, 555L, "2", "DC", EventoFicha.DEVOLUCAO_COMPRA, "user1");

        String esperadoPrefixo = "Este texto de defeito tem mais de tr";
        assertThat(esperadoPrefixo).hasSize(36);
        assertThat(ficha.getTextoDefeito()).startsWith(esperadoPrefixo);
        assertThat(ficha.getTextoDefeito()).contains("DC no.000555 em " + LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
    }

    @Test
    void textoDeDefeitoCurtoEhPreenchidoAte36AntesDoAppend() {
        PedidoDevolucaoCompra pedido = pedido();
        pedido.setFichaTecnicaUnicaLegado(1L);
        FichaTecnica ficha = new FichaTecnica();
        ficha.setTextoDefeito("Tela quebrada");
        when(fichaTecnicaRepository.findById(1L)).thenReturn(Optional.of(ficha));

        service.fechar(pedido, 7L, "1", "DC", EventoFicha.DEVOLUCAO_COMPRA, "user1");

        assertThat(ficha.getTextoDefeito()).startsWith("Tela quebrada");
        assertThat(ficha.getTextoDefeito().indexOf("DC no.")).isEqualTo(36);
    }
}
