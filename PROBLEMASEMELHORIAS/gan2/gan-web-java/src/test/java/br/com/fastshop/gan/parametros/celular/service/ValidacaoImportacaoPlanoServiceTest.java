package br.com.fastshop.gan.parametros.celular.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.parametros.celular.domain.LinhaImportacaoPlano;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida as checagens literais de {@code Imp_Planos()}. */
class ValidacaoImportacaoPlanoServiceTest {

    private final ValidacaoImportacaoPlanoService service = new ValidacaoImportacaoPlanoService();

    private LinhaImportacaoPlano linhaValida() {
        return new LinhaImportacaoPlano("VIVO", "PLANO1", "S", "R", "S", "3", new BigDecimal("50.00"));
    }

    @Test
    void linhaValidaNaoGeraErros() {
        assertThat(service.validarLinha(linhaValida(), true)).isEmpty();
    }

    @Test
    void operadoraNaoCadastradaGeraErro() {
        assertThat(service.validarLinha(linhaValida(), false))
                .containsExactly("Operadora nao cadastrada: VIVO");
    }

    @Test
    void operadoraMuitoLongaGeraErroDeTamanho() {
        LinhaImportacaoPlano linha = new LinhaImportacaoPlano("OPERADORA_MUITO_LONGA", "PLANO1", "S", "R", "S",
                "3", new BigDecimal("50.00"));

        assertThat(service.validarLinha(linha, true)).containsExactly("Operadora invalida: OPERADORA_MUITO_LONGA");
    }

    @Test
    void codigoDoPlanoVazioGeraErro() {
        LinhaImportacaoPlano linha = new LinhaImportacaoPlano("VIVO", "", "S", "R", "S", "3", new BigDecimal("50.00"));

        assertThat(service.validarLinha(linha, true)).contains("Codigo do Plano Invalido: ");
    }

    @Test
    void planoAtivoForaDoDominioGeraErro() {
        LinhaImportacaoPlano linha = new LinhaImportacaoPlano("VIVO", "PLANO1", "X", "R", "S", "3",
                new BigDecimal("50.00"));

        assertThat(service.validarLinha(linha, true)).contains("Plano Ativo Invalido: X");
    }

    @Test
    void tipoPlanoForaDoDominioGeraErro() {
        LinhaImportacaoPlano linha = new LinhaImportacaoPlano("VIVO", "PLANO1", "S", "X", "S", "3",
                new BigDecimal("50.00"));

        assertThat(service.validarLinha(linha, true)).contains("Tipo de Plano invalido: X");
    }

    @Test
    void modalidadeForaDoDominioGeraErro() {
        LinhaImportacaoPlano linha = new LinhaImportacaoPlano("VIVO", "PLANO1", "S", "R", "S", "9",
                new BigDecimal("50.00"));

        assertThat(service.validarLinha(linha, true)).contains("Modalidade invalida: 9");
    }

    @Test
    void valorPlanoNegativoGeraErro() {
        LinhaImportacaoPlano linha = new LinhaImportacaoPlano("VIVO", "PLANO1", "S", "R", "S", "3",
                new BigDecimal("-1.00"));

        assertThat(service.validarLinha(linha, true)).contains("Valor do Plano invalido: -1.00");
    }

    @Test
    void valorPlanoZeroEValido() {
        LinhaImportacaoPlano linha = new LinhaImportacaoPlano("VIVO", "PLANO1", "S", "R", "S", "3", BigDecimal.ZERO);

        assertThat(service.validarLinha(linha, true)).isEmpty();
    }

    @Test
    void acumulaMultiplosErrosNaMesmaLinha() {
        LinhaImportacaoPlano linha = new LinhaImportacaoPlano("VIVO", "PLANO1", "X", "X", "X", "9",
                new BigDecimal("-1.00"));

        assertThat(service.validarLinha(linha, true)).hasSize(5);
    }
}
