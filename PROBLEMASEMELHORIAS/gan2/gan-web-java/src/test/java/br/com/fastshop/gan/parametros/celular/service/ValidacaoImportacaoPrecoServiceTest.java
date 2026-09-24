package br.com.fastshop.gan.parametros.celular.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.parametros.celular.domain.LinhaImportacaoPreco;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Valida as checagens literais de {@code Imp_PrecoCelPlanos()}. */
class ValidacaoImportacaoPrecoServiceTest {

    private final ValidacaoImportacaoPrecoService service = new ValidacaoImportacaoPrecoService();

    private LinhaImportacaoPreco linhaValida() {
        return new LinhaImportacaoPreco("96", "PROD001", "VIVO", "PLANO1", new BigDecimal("100.00"),
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), new BigDecimal("10.00"), "S", "01", "3");
    }

    @Test
    void linhaValidaComTodasReferenciasExistentesNaoGeraErros() {
        assertThat(service.validarLinha(linhaValida(), true, true, true, true, true)).isEmpty();
    }

    @Test
    void tabelaNaoCadastradaGeraErro() {
        assertThat(service.validarLinha(linhaValida(), false, true, true, true, true))
                .contains("Tabela de Venda nao cadastrada: 96");
    }

    @Test
    void produtoNaoCadastradoGeraErro() {
        assertThat(service.validarLinha(linhaValida(), true, false, true, true, true))
                .contains("Produto nao cadastrado: PROD001");
    }

    @Test
    void operadoraNaoCadastradaGeraErro() {
        assertThat(service.validarLinha(linhaValida(), true, true, false, true, true))
                .contains("Operadora nao cadastrada: VIVO");
    }

    @Test
    void planoNaoCadastradoEmFcadcelGeraErro() {
        assertThat(service.validarLinha(linhaValida(), true, true, true, false, true))
                .contains("Codigo de Plano nao cadastrado: PLANO1");
    }

    @Test
    void precoZeroNaoEAceitoDiferenteDeValorDoPlano() {
        LinhaImportacaoPreco linha = new LinhaImportacaoPreco("96", "PROD001", "VIVO", "PLANO1", BigDecimal.ZERO,
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), new BigDecimal("10.00"), "S", "01", "3");

        assertThat(service.validarLinha(linha, true, true, true, true, true)).contains("Preco invalido: 0");
    }

    @Test
    void dataFimAnteriorADataInicioGeraErro() {
        LinhaImportacaoPreco linha = new LinhaImportacaoPreco("96", "PROD001", "VIVO", "PLANO1",
                new BigDecimal("100.00"), LocalDate.of(2026, 6, 1), LocalDate.of(2026, 1, 1),
                new BigDecimal("10.00"), "S", "01", "3");

        assertThat(service.validarLinha(linha, true, true, true, true, true))
                .contains("Vigencia - Data de Termino inferior a Data de Inicio: 2026-01-01");
    }

    @Test
    void valorRebateNegativoGeraErro() {
        LinhaImportacaoPreco linha = new LinhaImportacaoPreco("96", "PROD001", "VIVO", "PLANO1",
                new BigDecimal("100.00"), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
                new BigDecimal("-1.00"), "S", "01", "3");

        assertThat(service.validarLinha(linha, true, true, true, true, true))
                .contains("Valor do Rebate invalido: -1.00");
    }

    @Test
    void ativoForaDoDominioGeraErro() {
        LinhaImportacaoPreco linha = new LinhaImportacaoPreco("96", "PROD001", "VIVO", "PLANO1",
                new BigDecimal("100.00"), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
                new BigDecimal("10.00"), "X", "01", "3");

        assertThat(service.validarLinha(linha, true, true, true, true, true)).contains("Preco Ativo Invalido: X");
    }

    @Test
    void condicaoPagamentoNaoCadastradaGeraErro() {
        assertThat(service.validarLinha(linhaValida(), true, true, true, true, false))
                .contains("Condicao de Pagamento nao cadastrada: 01");
    }

    @Test
    void modalidadeForaDoDominioGeraErro() {
        LinhaImportacaoPreco linha = new LinhaImportacaoPreco("96", "PROD001", "VIVO", "PLANO1",
                new BigDecimal("100.00"), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
                new BigDecimal("10.00"), "S", "01", "9");

        assertThat(service.validarLinha(linha, true, true, true, true, true)).contains("Modalidade invalida: 9");
    }
}
