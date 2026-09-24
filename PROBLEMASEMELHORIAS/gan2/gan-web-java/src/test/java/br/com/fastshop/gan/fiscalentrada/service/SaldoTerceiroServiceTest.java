package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalentrada.domain.MovimentoTerceiro;
import br.com.fastshop.gan.fiscalentrada.domain.SaldoTerceiro;
import br.com.fastshop.gan.fiscalentrada.domain.VesTerceiro;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Valida o saldo de estoque de terceiros (consignação) — equivalente a
 * {@code ETERC}/{@code ETERCMOV}/{@code conf_terc.prg}.
 */
class SaldoTerceiroServiceTest {

    private final SaldoTerceiroService service = new SaldoTerceiroService();

    @Test
    void entradaSomaAoSaldo() {
        SaldoTerceiro saldo = service.recalcular(List.of(
                new MovimentoTerceiro(new BigDecimal("10"), new BigDecimal("100.00"), VesTerceiro.ENTRADA)));

        assertThat(saldo.quantidade()).isEqualByComparingTo("10");
        assertThat(saldo.valor()).isEqualByComparingTo("100.00");
    }

    @Test
    void saidaSubtraiDoSaldo() {
        SaldoTerceiro saldo = service.recalcular(List.of(
                new MovimentoTerceiro(new BigDecimal("10"), new BigDecimal("100.00"), VesTerceiro.ENTRADA),
                new MovimentoTerceiro(new BigDecimal("4"), new BigDecimal("40.00"), VesTerceiro.SAIDA)));

        assertThat(saldo.quantidade()).isEqualByComparingTo("6");
        assertThat(saldo.valor()).isEqualByComparingTo("60.00");
    }

    @Test
    void listaVaziaRetornaSaldoZero() {
        SaldoTerceiro saldo = service.recalcular(List.of());

        assertThat(saldo.quantidade()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(saldo.valor()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void recalculoSempreDoZeroNaoAcumulaErroDeIncrementoIncremental() {
        // Simula "cancelamento": remove um movimento da lista e recalcula do zero, em vez de
        // aplicar um decremento sobre um saldo ja persistido (correcao estrutural do achado da
        // Fase 2 sobre o bug de calculo de RVAL em canc_dev.prg no ambiente Oracle).
        List<MovimentoTerceiro> comTresMovimentos = List.of(
                new MovimentoTerceiro(new BigDecimal("10"), new BigDecimal("100.00"), VesTerceiro.ENTRADA),
                new MovimentoTerceiro(new BigDecimal("5"), new BigDecimal("50.00"), VesTerceiro.ENTRADA),
                new MovimentoTerceiro(new BigDecimal("3"), new BigDecimal("30.00"), VesTerceiro.SAIDA));
        List<MovimentoTerceiro> apósCancelarOSegundo = List.of(
                comTresMovimentos.get(0), comTresMovimentos.get(2));

        SaldoTerceiro saldoOriginal = service.recalcular(comTresMovimentos);
        SaldoTerceiro saldoAposCancelamento = service.recalcular(apósCancelarOSegundo);

        assertThat(saldoOriginal.quantidade()).isEqualByComparingTo("12");
        assertThat(saldoAposCancelamento.quantidade()).isEqualByComparingTo("7");
    }

    @Test
    void correcaoAchadoFase2_inverteVesEmRelacaoATfunc() {
        // Documento que ENTRA no estoque proprio da Fast Shop (TFUNC="E") vira SAIDA do ponto de
        // vista do terceiro (o consignante esta perdendo mercadoria).
        assertThat(service.inverterDeTfunc(true)).isEqualTo(VesTerceiro.SAIDA);
        assertThat(service.inverterDeTfunc(false)).isEqualTo(VesTerceiro.ENTRADA);
    }

    @Test
    void semMovimentosRestantesDeveExcluirLinhaDeSaldo() {
        assertThat(service.deveExcluirLinhaDeSaldo(List.of())).isTrue();
    }

    @Test
    void comMovimentosRestantesNaoDeveExcluirLinhaDeSaldo() {
        List<MovimentoTerceiro> restantes = List.of(
                new MovimentoTerceiro(BigDecimal.ONE, BigDecimal.TEN, VesTerceiro.ENTRADA));

        assertThat(service.deveExcluirLinhaDeSaldo(restantes)).isFalse();
    }
}
