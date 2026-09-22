package br.com.fastshop.gan.trocas.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.trocas.domain.StatusFicha;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * Valida os percentuais/piso de crédito de docs-claude/business-rules/04a-nucleo-fluxo-trocas.md
 * ("Cobrança de taxa administrativa / valor de crédito (RCT_VR)").
 */
class TaxaAdministrativaServiceTest {

    private final TaxaAdministrativaService service =
            new TaxaAdministrativaService(new BigDecimal("10"), new BigDecimal("30"), new BigDecimal("27.1"));

    @Test
    void semEmbalagemCobraDezPorCentoDoValorDoProduto() {
        BigDecimal valorMinimo = service.calcularValorMinimo(
                StatusFicha.SEM_EMBALAGEM, new BigDecimal("1000.00"), new BigDecimal("1500.00"), null);

        assertThat(valorMinimo).isEqualByComparingTo("100.00");
    }

    @Test
    void abertoCobraTrintaPorCentoPorPadrao() {
        BigDecimal valorMinimo = service.calcularValorMinimo(
                StatusFicha.ABERTO, new BigDecimal("1000.00"), new BigDecimal("1500.00"), null);

        assertThat(valorMinimo).isEqualByComparingTo("300.00");
    }

    @Test
    void abertoAceitaPercentualPersonalizado() {
        BigDecimal valorMinimo = service.calcularValorMinimo(
                StatusFicha.ABERTO, new BigDecimal("1000.00"), new BigDecimal("1500.00"), new BigDecimal("15"));

        assertThat(valorMinimo).isEqualByComparingTo("150.00");
    }

    @Test
    void lacradoComMaisDe45DiasCobraVinteSeteVirgulaUmPorCentoDoValorTotalDaNf() {
        BigDecimal valorMinimo = service.calcularValorMinimo(
                StatusFicha.LACRADO_MAIS_45_DIAS, new BigDecimal("1000.00"), new BigDecimal("2000.00"), null);

        assertThat(valorMinimo).isEqualByComparingTo("542.00");
    }

    @Test
    void statusLiberadaNaoCobraNada() {
        BigDecimal valorMinimo = service.calcularValorMinimo(
                StatusFicha.LIBERADA, new BigDecimal("1000.00"), new BigDecimal("2000.00"), null);

        assertThat(valorMinimo).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void valorAcimaDoMinimoENaoExigeNadaAMais() {
        service.validarValorCredito(new BigDecimal("200.00"), new BigDecimal("100.00"), false, null);
        // não lança exceção
    }

    @Test
    void valorAbaixoDoMinimoSemUsuarioPrivilegiadoEBloqueado() {
        assertThatThrownBy(() -> service.validarValorCredito(new BigDecimal("50.00"), new BigDecimal("100.00"), false, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("aprovador privilegiado");
    }

    @Test
    void diferencaPequenaComUsuarioPrivilegiadoNaoExigeJustificativa() {
        // diferença de R$1,00 <= tolerância de R$2,00
        service.validarValorCredito(new BigDecimal("99.00"), new BigDecimal("100.00"), true, null);
    }

    @Test
    void diferencaMaiorQueDoisReaisExigeJustificativaDeVerdade() {
        assertThatThrownBy(() -> service.validarValorCredito(new BigDecimal("50.00"), new BigDecimal("100.00"), true, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Justificativa obrigatória");

        assertThatThrownBy(() -> service.validarValorCredito(new BigDecimal("50.00"), new BigDecimal("100.00"), true, "curta"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Justificativa obrigatória");

        // Com justificativa de verdade (>=6 caracteres), passa.
        service.validarValorCredito(new BigDecimal("50.00"), new BigDecimal("100.00"), true, "Cliente negociou desconto adicional");
    }
}
