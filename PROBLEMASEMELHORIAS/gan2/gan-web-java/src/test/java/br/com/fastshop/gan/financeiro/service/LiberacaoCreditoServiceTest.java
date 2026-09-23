package br.com.fastshop.gan.financeiro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.financeiro.domain.AlcadaCredito;
import br.com.fastshop.gan.financeiro.domain.LiberacaoCredito;
import br.com.fastshop.gan.financeiro.domain.TituloReceber;
import br.com.fastshop.gan.financeiro.repository.LiberacaoCreditoRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida a efetivação da liberação de crédito — equivalente a {@code LiberarCredito}
 * (`libera_credito.prg:770-859`).
 */
class LiberacaoCreditoServiceTest {

    private LiberacaoCreditoRepository repository;
    private CreditoElegibilidadeService elegibilidade;
    private AlcadaCreditoService alcadaService;
    private LiberacaoCreditoService service;
    private TituloReceber titulo;
    private AlcadaCredito alcadaComAcesso;

    @BeforeEach
    void setUp() {
        repository = mock(LiberacaoCreditoRepository.class);
        elegibilidade = mock(CreditoElegibilidadeService.class);
        alcadaService = mock(AlcadaCreditoService.class);
        service = new LiberacaoCreditoService(repository, elegibilidade, alcadaService);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        titulo = new TituloReceber();
        titulo.setEmpresa(1);
        titulo.setFilial("01");
        titulo.setNumeroDocumento("123456");
        titulo.setSerie("1");
        titulo.setCodigoCliente("999");
        titulo.setTabela("91");
        titulo.setValor(new BigDecimal("-100"));
        titulo.setDataEmissao(LocalDate.now());
        titulo.setDataVencimento(LocalDate.now());

        alcadaComAcesso = new AlcadaCredito(Set.of("91"), Set.of("01"));
    }

    @Test
    void liberaComSucessoQuandoElegivelEComAlcada() {
        when(elegibilidade.isElegivel(titulo)).thenReturn(true);
        when(alcadaService.temAlcadaParaTabela(alcadaComAcesso, "91")).thenReturn(true);
        when(repository.findByEmpresaAndFilialAndNumeroDocumentoAndSerie(1, "01", "123456", "1"))
                .thenReturn(Optional.empty());

        LiberacaoCredito liberacao = service.liberar(titulo, alcadaComAcesso, "01", "Fulano", "flogin");

        assertThat(liberacao.getFilialLiberacao()).isEqualTo("01");
        assertThat(liberacao.getValor()).isEqualByComparingTo("100");
    }

    @Test
    void reliberacaoDeCreditoJaLiberadoEPermitida() {
        when(elegibilidade.isElegivel(titulo)).thenReturn(false); // já baixado/reservado por outro fluxo não é o caso aqui
        when(alcadaService.temAlcadaParaTabela(alcadaComAcesso, "91")).thenReturn(true);
        LiberacaoCredito existente = new LiberacaoCredito();
        when(repository.findByEmpresaAndFilialAndNumeroDocumentoAndSerie(1, "01", "123456", "1"))
                .thenReturn(Optional.of(existente));

        LiberacaoCredito liberacao = service.liberar(titulo, alcadaComAcesso, "01", "Fulano", "flogin");

        verify(repository).delete(existente);
        assertThat(liberacao).isNotNull();
    }

    @Test
    void naoElegivelSemLiberacaoExistenteLancaExcecao() {
        when(elegibilidade.isElegivel(titulo)).thenReturn(false);
        when(repository.findByEmpresaAndFilialAndNumeroDocumentoAndSerie(1, "01", "123456", "1"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.liberar(titulo, alcadaComAcesso, "01", "Fulano", "flogin"))
                .isInstanceOf(RegraNegocioException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void semAlcadaParaTabelaLancaExcecao() {
        when(elegibilidade.isElegivel(titulo)).thenReturn(true);
        when(alcadaService.temAlcadaParaTabela(any(), any())).thenReturn(false);

        assertThatThrownBy(() -> service.liberar(titulo, alcadaComAcesso, "01", "Fulano", "flogin"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("alcada");
    }

    @Test
    void semAlcadaParaFilialLancaExcecao() {
        when(elegibilidade.isElegivel(titulo)).thenReturn(true);
        when(alcadaService.temAlcadaParaTabela(any(), any())).thenReturn(true);
        AlcadaCredito semFilial = new AlcadaCredito(Set.of("91"), Set.of("02"));

        assertThatThrownBy(() -> service.liberar(titulo, semFilial, "01", "Fulano", "flogin"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("filial");
    }
}
