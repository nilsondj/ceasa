package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalsaida.domain.RegraExclusaoIcmsBasePisCofins;
import br.com.fastshop.gan.fiscalsaida.domain.ResultadoPisCofins;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida as três regras vigentes de exclusão do ICMS da base de PIS/COFINS ("tese do século"). */
class BaseCalculoPisCofinsServiceTest {

    private BaseCalculoPisCofinsService service;

    @BeforeEach
    void setUp() {
        service = new BaseCalculoPisCofinsService(new ArredondamentoFiscalService());
    }

    @Test
    void regraZeroNaoExcluiNadaDaBase() {
        ResultadoPisCofins resultado = service.calcular(RegraExclusaoIcmsBasePisCofins.SEM_EXCLUSAO,
                new BigDecimal("1000"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("180"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1.65"), new BigDecimal("7.6"));

        assertThat(resultado.basePis()).isEqualByComparingTo("1000.00");
        assertThat(resultado.valorPis()).isEqualByComparingTo("16.50");
        assertThat(resultado.valorCofins()).isEqualByComparingTo("76.00");
    }

    @Test
    void regraUmExcluiIcmsProprioEDifal() {
        ResultadoPisCofins resultado = service.calcular(RegraExclusaoIcmsBasePisCofins.EXCLUI_ICMS_PROPRIO_E_DIFAL,
                new BigDecimal("1000"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("180"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1.65"), new BigDecimal("7.6"));

        assertThat(resultado.basePis()).isEqualByComparingTo("820.00");
        assertThat(resultado.valorPis()).isEqualByComparingTo("13.53");
    }

    @Test
    void regraDoisExcluiTambemIcmsRetidoOuEfetivo() {
        ResultadoPisCofins resultado = service.calcular(
                RegraExclusaoIcmsBasePisCofins.EXCLUI_ICMS_PROPRIO_DIFAL_E_RETIDO,
                new BigDecimal("1000"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("180"),
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("20"), new BigDecimal("1.65"), new BigDecimal("7.6"));

        assertThat(resultado.basePis()).isEqualByComparingTo("800.00");
        assertThat(resultado.valorPis()).isEqualByComparingTo("13.20");
        assertThat(resultado.valorCofins()).isEqualByComparingTo("60.80");
    }
}
