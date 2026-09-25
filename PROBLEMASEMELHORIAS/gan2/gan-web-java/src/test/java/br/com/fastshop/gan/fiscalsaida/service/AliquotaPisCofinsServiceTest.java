package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalsaida.domain.ExcecaoPisCofins;
import br.com.fastshop.gan.fiscalsaida.domain.ResultadoAliquotaPisCofins;
import org.junit.jupiter.api.Test;

/** Valida as alíquotas-padrão de PIS/COFINS e as zeragens por exceção. */
class AliquotaPisCofinsServiceTest {

    private final AliquotaPisCofinsService service = new AliquotaPisCofinsService();

    @Test
    void semExcecaoUsaAliquotasPadraoDoRegimeNaoCumulativo() {
        ResultadoAliquotaPisCofins resultado = service.resolver(null, false);

        assertThat(resultado.aliquotaPis()).isEqualByComparingTo("1.65");
        assertThat(resultado.aliquotaCofins()).isEqualByComparingTo("7.6");
    }

    @Test
    void excecaoMonofasicoZeraAmbasAsAliquotas() {
        ResultadoAliquotaPisCofins resultado = service.resolver(ExcecaoPisCofins.MONOFASICO, false);

        assertThat(resultado.aliquotaPis()).isEqualByComparingTo("0");
        assertThat(resultado.aliquotaCofins()).isEqualByComparingTo("0");
    }

    @Test
    void linhaCarAudioZeraMesmoSemExcecaoCadastrada() {
        ResultadoAliquotaPisCofins resultado = service.resolver(null, true);

        assertThat(resultado.aliquotaPis()).isEqualByComparingTo("0");
        assertThat(resultado.aliquotaCofins()).isEqualByComparingTo("0");
    }
}
