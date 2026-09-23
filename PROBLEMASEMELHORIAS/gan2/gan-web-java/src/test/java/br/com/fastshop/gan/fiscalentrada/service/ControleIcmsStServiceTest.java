package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.fiscalentrada.domain.ControleIcmsSt;
import br.com.fastshop.gan.fiscalentrada.repository.ControleIcmsStRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida o controle de recolhimento de ICMS-ST — equivalente ao fluxo de confirmação de {@code relst.prg}. */
class ControleIcmsStServiceTest {

    private ControleIcmsStRepository repository;
    private ControleIcmsStService service;
    private final LocalDate dataEmissao = LocalDate.of(2026, 3, 1);

    @BeforeEach
    void setUp() {
        repository = mock(ControleIcmsStRepository.class);
        service = new ControleIcmsStService(repository);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void confirmarRecolhimentoCriaRegistroNovoJaMarcadoComoPago() {
        when(repository.findByCnpjFornecedorAndNumeroNotaFiscalAndDataEmissaoNotaAndCodigoProduto(
                "12345678000199", "1001", dataEmissao, "000123")).thenReturn(Optional.empty());

        ControleIcmsSt controle = service.confirmarRecolhimento("12345678000199", "1001", dataEmissao, "000123",
                new BigDecimal("150.00"), null, "fiscal1");

        assertThat(controle.isPago()).isTrue();
        assertThat(controle.getValorSt()).isEqualByComparingTo("150.00");
        assertThat(controle.getDataPagamento()).isEqualTo(LocalDate.now());
        assertThat(controle.getObservacaoPagamento()).startsWith("fiscal1 ");
    }

    @Test
    void confirmarRecolhimentoAtualizaRegistroExistenteNaoContabilizado() {
        ControleIcmsSt existente = new ControleIcmsSt();
        existente.setValorSt(new BigDecimal("100.00"));
        when(repository.findByCnpjFornecedorAndNumeroNotaFiscalAndDataEmissaoNotaAndCodigoProduto(
                "12345678000199", "1001", dataEmissao, "000123")).thenReturn(Optional.of(existente));

        ControleIcmsSt controle = service.confirmarRecolhimento("12345678000199", "1001", dataEmissao, "000123",
                new BigDecimal("200.00"), LocalDate.of(2026, 3, 10), "fiscal1");

        assertThat(controle.getValorSt()).isEqualByComparingTo("200.00");
        assertThat(controle.getDataPagamento()).isEqualTo(LocalDate.of(2026, 3, 10));
    }

    @Test
    void confirmarRecolhimentoEmRegistroJaContabilizadoLancaExcecao() {
        ControleIcmsSt existente = new ControleIcmsSt();
        existente.setContabilizado(true);
        when(repository.findByCnpjFornecedorAndNumeroNotaFiscalAndDataEmissaoNotaAndCodigoProduto(
                any(), any(), any(), any())).thenReturn(Optional.of(existente));

        assertThatThrownBy(() -> service.confirmarRecolhimento("cnpj", "nf", dataEmissao, "prod",
                BigDecimal.TEN, null, "user")).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void importarComoPagoSemRegistroExistenteLancaExcecao() {
        when(repository.findByCnpjFornecedorAndNumeroNotaFiscalAndDataEmissaoNotaAndCodigoProduto(
                any(), any(), any(), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.importarComoPago("cnpj", "nf", dataEmissao, "prod", "user"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("nao localizada");
    }

    @Test
    void importarComoPagoMarcaRegistroExistenteComoPago() {
        ControleIcmsSt existente = new ControleIcmsSt();
        when(repository.findByCnpjFornecedorAndNumeroNotaFiscalAndDataEmissaoNotaAndCodigoProduto(
                any(), any(), any(), any())).thenReturn(Optional.of(existente));

        ControleIcmsSt resultado = service.importarComoPago("cnpj", "nf", dataEmissao, "prod", "user");

        assertThat(resultado.isPago()).isTrue();
        assertThat(resultado.getDataPagamento()).isEqualTo(LocalDate.now());
    }

    @Test
    void importarComoPagoEmRegistroJaContabilizadoLancaExcecao() {
        ControleIcmsSt existente = new ControleIcmsSt();
        existente.setContabilizado(true);
        when(repository.findByCnpjFornecedorAndNumeroNotaFiscalAndDataEmissaoNotaAndCodigoProduto(
                any(), any(), any(), any())).thenReturn(Optional.of(existente));

        assertThatThrownBy(() -> service.importarComoPago("cnpj", "nf", dataEmissao, "prod", "user"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void gerarGareSemPagamentoLancaExcecao() {
        ControleIcmsSt controle = new ControleIcmsSt();

        assertThatThrownBy(() -> service.gerarGare(controle)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void gerarGareComPagamentoMarcaFlag() {
        ControleIcmsSt controle = new ControleIcmsSt();
        controle.setPago(true);

        service.gerarGare(controle);

        assertThat(controle.isGareGerada()).isTrue();
    }

    @Test
    void contabilizarSemPagamentoLancaExcecao() {
        ControleIcmsSt controle = new ControleIcmsSt();

        assertThatThrownBy(() -> service.contabilizar(controle)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void contabilizarComPagamentoMarcaFlag() {
        ControleIcmsSt controle = new ControleIcmsSt();
        controle.setPago(true);

        service.contabilizar(controle);

        assertThat(controle.isContabilizado()).isTrue();
    }

    @Test
    void contabilizarDuasVezesLancaExcecaoNaSegunda() {
        ControleIcmsSt controle = new ControleIcmsSt();
        controle.setPago(true);
        service.contabilizar(controle);

        assertThatThrownBy(() -> service.contabilizar(controle)).isInstanceOf(RegraNegocioException.class);
    }
}
