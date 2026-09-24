package br.com.fastshop.gan.parametros.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.parametros.domain.FaturaFreteTransportadora;
import br.com.fastshop.gan.parametros.repository.FaturaFreteTransportadoraRepository;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a efetivação de fatura: gera título só na primeira vez, exige data de emissão. */
class GeracaoTituloFreteServiceTest {

    private FaturaFreteTransportadoraRepository repository;
    private GeracaoTituloFreteService service;

    @BeforeEach
    void setUp() {
        repository = mock(FaturaFreteTransportadoraRepository.class);
        service = new GeracaoTituloFreteService(repository);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void semDataDeEmissaoLancaExcecao() {
        FaturaFreteTransportadora fatura = new FaturaFreteTransportadora();

        assertThatThrownBy(() -> service.efetivar(fatura)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void primeiraEfetivacaoGeraNovoTitulo() {
        FaturaFreteTransportadora fatura = new FaturaFreteTransportadora();
        fatura.setDataEmissao(LocalDate.now());
        fatura.setTituloGerado(false);

        boolean gerouNovo = service.efetivar(fatura);

        assertThat(gerouNovo).isTrue();
        assertThat(fatura.isTituloGerado()).isTrue();
        verify(repository, times(1)).save(fatura);
    }

    @Test
    void reaberturaComTituloJaGeradoNaoGeraNovamente() {
        FaturaFreteTransportadora fatura = new FaturaFreteTransportadora();
        fatura.setDataEmissao(LocalDate.now());
        fatura.setTituloGerado(true);

        boolean gerouNovo = service.efetivar(fatura);

        assertThat(gerouNovo).isFalse();
        assertThat(fatura.isTituloGerado()).isTrue();
    }

    @Test
    void confirmarDataEmissaoSoPreencheQuandoVazia() {
        FaturaFreteTransportadora fatura = new FaturaFreteTransportadora();
        LocalDate original = LocalDate.of(2020, 1, 1);
        fatura.setDataEmissao(original);

        service.confirmarDataEmissao(fatura, LocalDate.now());

        assertThat(fatura.getDataEmissao()).isEqualTo(original);
    }
}
