package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalsaida.service.ArredondamentoFiscalService;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida o cálculo de impostos de Reg_NF_Ent_LF (ganlib1.prg:2355-2356,2376,2384). */
class CalculoImpostoLivroFiscalServiceTest {

    private final CalculoImpostoLivroFiscalService service =
            new CalculoImpostoLivroFiscalService(new ArredondamentoFiscalService());

    @Test
    void calcularValorIpiAplicaAliquotaSobreBase() {
        BigDecimal resultado = service.calcularValorIpi(new BigDecimal("1000"), new BigDecimal("10"));

        assertThat(resultado).isEqualByComparingTo("100");
    }

    @Test
    void calcularValorIcmsAplicaAliquotaSobreBase() {
        BigDecimal resultado = service.calcularValorIcms(new BigDecimal("500"), new BigDecimal("18"));

        assertThat(resultado).isEqualByComparingTo("90");
    }

    @Test
    void calcularValorIpiPorItemTruncaEmVezDeArredondar() {
        BigDecimal resultado = service.calcularValorIpiPorItem(
                new BigDecimal("3"), new BigDecimal("33.33"), new BigDecimal("10"));

        assertThat(resultado).isEqualByComparingTo("9.99");
    }

    @Test
    void calcularBasePisCofinsSomaItemMaisIpiMaisFreteETrunca() {
        BigDecimal resultado = service.calcularBasePisCofins(
                BigDecimal.ONE, new BigDecimal("15.999"), BigDecimal.ZERO, BigDecimal.ZERO);

        assertThat(resultado).isEqualByComparingTo("15.99");
    }
}
