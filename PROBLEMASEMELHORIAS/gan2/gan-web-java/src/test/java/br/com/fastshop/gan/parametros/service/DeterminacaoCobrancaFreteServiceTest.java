package br.com.fastshop.gan.parametros.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.parametros.domain.CodigoFrete;
import br.com.fastshop.gan.parametros.domain.ContextoCobrancaFrete;
import br.com.fastshop.gan.parametros.domain.ResultadoCobrancaFrete;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida o portão de entrada de {@code VrfFrete()}: BNDES, CFRET, retirada, ECF/NFC-e, valor mínimo. */
class DeterminacaoCobrancaFreteServiceTest {

    private final DeterminacaoCobrancaFreteService service = new DeterminacaoCobrancaFreteService();

    @Test
    void cartaoBndesNuncaCobraFrete() {
        var contexto = new ContextoCobrancaFrete(CodigoFrete.ZERO, false, true, true, false);

        ResultadoCobrancaFrete resultado = service.decidir(contexto);

        assertThat(resultado.isentoBndes()).isTrue();
        assertThat(resultado.calcula()).isFalse();
    }

    @Test
    void codigoUmRetornaAlertaSemCalcular() {
        var contexto = new ContextoCobrancaFrete(CodigoFrete.UM, false, true, false, false);

        ResultadoCobrancaFrete resultado = service.decidir(contexto);

        assertThat(resultado.calcula()).isFalse();
        assertThat(resultado.mensagemAlerta()).contains("transportadora");
    }

    @Test
    void retiradaNaoCalculaFrete() {
        var contexto = new ContextoCobrancaFrete(CodigoFrete.ZERO, true, true, false, false);

        assertThat(service.decidir(contexto).calcula()).isFalse();
    }

    @Test
    void campoRetiradaVazioNaoCalculaFrete() {
        var contexto = new ContextoCobrancaFrete(CodigoFrete.ZERO, false, false, false, false);

        assertThat(service.decidir(contexto).calcula()).isFalse();
    }

    @Test
    void codigoZeroOuDoisComRetiradaPreenchidaCalculaFrete() {
        assertThat(service.decidir(new ContextoCobrancaFrete(CodigoFrete.ZERO, false, true, false, false)).calcula())
                .isTrue();
        assertThat(service.decidir(new ContextoCobrancaFrete(CodigoFrete.DOIS, false, true, false, false)).calcula())
                .isTrue();
    }

    @Test
    void filialComEquipamentoFiscalBloqueiaVendaComFrete() {
        var contexto = new ContextoCobrancaFrete(CodigoFrete.ZERO, false, true, false, true);

        assertThatThrownBy(() -> service.decidir(contexto))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("ECF/NFC-e/MFE/SAT");
    }

    @Test
    void valorInformadoMenorQueCalculadoLancaExcecao() {
        assertThatThrownBy(() -> service.validarValorInformado(new BigDecimal("10.00"), new BigDecimal("20.00"), true))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Valor para Frete Invalido");
    }

    @Test
    void valorInformadoMaiorOuIgualPassaSemErro() {
        service.validarValorInformado(new BigDecimal("20.00"), new BigDecimal("20.00"), true);
    }

    @Test
    void semTabelaAplicavelNaoValidaValorMinimo() {
        service.validarValorInformado(new BigDecimal("0.00"), new BigDecimal("999.00"), false);
    }
}
