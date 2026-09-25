package br.com.fastshop.gan.catalogo.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida a cascata de comissão hardcoded de revetb.prg (revetb.prg:119-143,405-430). */
class RegraComissaoRevetbServiceTest {

    private final RegraComissaoRevetbService service = new RegraComissaoRevetbService();

    @Test
    void linhaArForaDaTabelaLcRecebeUmEMeioPorCento() {
        assertThat(service.calcular("01", "01", "AR", "PROD1")).isEqualByComparingTo("1.5");
    }

    @Test
    void linhaArNaTabelaLcCaiParaARegraDeTabela() {
        assertThat(service.calcular("LC", "01", "AR", "PROD1")).isEqualByComparingTo("0.5");
    }

    @Test
    void tabelasComMeioPorCentoSempre() {
        for (String tabela : new String[] {"68", "71", "72", "73", "LC", "PS"}) {
            assertThat(service.calcular(tabela, "01", "OUTRA", "PROD1"))
                    .as("tabela %s", tabela).isEqualByComparingTo("0.5");
        }
    }

    @Test
    void tabelasZeradasSalvoNaFilial71() {
        for (String tabela : new String[] {"58", "92", "FI"}) {
            assertThat(service.calcular(tabela, "01", "OUTRA", "PROD1"))
                    .as("tabela %s fora da 71", tabela).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(service.calcular(tabela, "71", "OUTRA", "PROD1"))
                    .as("tabela %s na filial 71", tabela).isEqualByComparingTo("0.5");
        }
    }

    @Test
    void tabelasFixasEmMeioPorCento() {
        assertThat(service.calcular("74", "01", "OUTRA", "PROD1")).isEqualByComparingTo("0.5");
        assertThat(service.calcular("AE", "01", "OUTRA", "PROD1")).isEqualByComparingTo("0.5");
    }

    @Test
    void produtoS800RecebeTresPorCento() {
        assertThat(service.calcular("01", "01", "OUTRA", "S800XYZ")).isEqualByComparingTo("3");
    }

    @Test
    void linhasElUtPrRecebemUmVirgulaSetentaECincoPorCento() {
        for (String linha : new String[] {"EL", "UT", "PR"}) {
            assertThat(service.calcular("01", "01", linha, "PROD1"))
                    .as("linha %s", linha).isEqualByComparingTo("1.75");
        }
    }

    @Test
    void casoPadraoRecebeUmPorCento() {
        assertThat(service.calcular("01", "01", "OUTRA", "PROD1")).isEqualByComparingTo("1");
    }
}
