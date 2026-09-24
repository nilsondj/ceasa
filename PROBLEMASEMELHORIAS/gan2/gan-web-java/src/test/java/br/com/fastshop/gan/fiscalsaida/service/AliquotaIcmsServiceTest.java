package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida {@code my_aicm()}: alíquota-base por UF, exceções cadastradas, e a regra do importado interestadual. */
class AliquotaIcmsServiceTest {

    private final AliquotaIcmsService service = new AliquotaIcmsService();

    @Test
    void aliquotaBaseRjEVinte() {
        assertThat(service.aliquotaBase("RJ")).isEqualByComparingTo("20");
    }

    @Test
    void aliquotaBaseBaOuGoEDezessete() {
        assertThat(service.aliquotaBase("BA")).isEqualByComparingTo("17");
        assertThat(service.aliquotaBase("GO")).isEqualByComparingTo("17");
    }

    @Test
    void aliquotaBaseDemaisUfsEDezoito() {
        assertThat(service.aliquotaBase("SP")).isEqualByComparingTo("18");
    }

    @Test
    void produtoImportadoInterestadualSempreQuatroPorCento() {
        BigDecimal resultado = service.resolver("SP", true, true, new BigDecimal("18"), new BigDecimal("12"));

        assertThat(resultado).isEqualByComparingTo("4");
    }

    @Test
    void excecaoFicmExcTemPrecedenciaSobreFicms() {
        BigDecimal resultado = service.resolver("SP", true, false, new BigDecimal("15"), new BigDecimal("12"));

        assertThat(resultado).isEqualByComparingTo("15");
    }

    @Test
    void ficmsUsadoQuandoNaoHaExcecao() {
        BigDecimal resultado = service.resolver("SP", true, false, null, new BigDecimal("12"));

        assertThat(resultado).isEqualByComparingTo("12");
    }

    @Test
    void semCadastroUsaAliquotaBase() {
        BigDecimal resultado = service.resolver("RJ", false, false, null, null);

        assertThat(resultado).isEqualByComparingTo("20");
    }
}
