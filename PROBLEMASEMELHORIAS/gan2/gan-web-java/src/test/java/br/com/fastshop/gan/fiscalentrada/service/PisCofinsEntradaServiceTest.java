package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.fiscalentrada.domain.ContextoPisCofinsEntrada;
import br.com.fastshop.gan.fiscalentrada.domain.RegraPiscoent;
import br.com.fastshop.gan.fiscalentrada.domain.ResultadoPisCofins;
import br.com.fastshop.gan.fiscalentrada.repository.RegraPiscoentRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a cascata de PIS/COFINS na entrada — equivalente a {@code RetCST_PIS_COFINS_Entradas()}. */
class PisCofinsEntradaServiceTest {

    private RegraPiscoentRepository repository;
    private PisCofinsEntradaService service;

    @BeforeEach
    void setUp() {
        repository = mock(RegraPiscoentRepository.class);
        service = new PisCofinsEntradaService(repository);
    }

    private ContextoPisCofinsEntrada contexto(boolean mpBem, boolean bonificacao, boolean blocoK) {
        return new ContextoPisCofinsEntrada("1102", "LINHA1", "PROD1", "RR", false, mpBem, bonificacao, blocoK);
    }

    private RegraPiscoent regra(String cstPis, String cstCofins) {
        RegraPiscoent r = new RegraPiscoent();
        r.setCstPis(cstPis);
        r.setAliquotaPis(new BigDecimal("1.65"));
        r.setCstCofins(cstCofins);
        r.setAliquotaCofins(new BigDecimal("7.60"));
        return r;
    }

    @Test
    void materiaPrimaOuBemComReducaoNegativaIgnoraATabela() {
        ResultadoPisCofins resultado = service.determinar(contexto(true, false, false));

        assertThat(resultado.cstPis()).isEqualTo("98");
        assertThat(resultado.aliquotaPis()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(resultado.regra()).isEqualTo("SEM_CREDITO_MP_BEM_OU_BONIFICACAO");
    }

    @Test
    void notaOrigemBonificacaoIgnoraATabela() {
        ResultadoPisCofins resultado = service.determinar(contexto(false, true, false));

        assertThat(resultado.cstPis()).isEqualTo("98");
    }

    @Test
    void casamentoExatoNoPrimeiroNivelEUsado() {
        when(repository.findByCfopAndLinhaAndProdutoAndTipoMovimentoAndSuframa(
                "1102", "LINHA1", "PROD1", "RR", false))
                .thenReturn(Optional.of(regra("01", "01")));

        ResultadoPisCofins resultado = service.determinar(contexto(false, false, false));

        assertThat(resultado.cstPis()).isEqualTo("01");
        assertThat(resultado.regra()).isEqualTo("TABELA");
    }

    @Test
    void caiParaOUltimoNivelQuandoSoCuringaTotalCasa() {
        when(repository.findByCfopAndLinhaAndProdutoAndTipoMovimentoAndSuframa(
                "1102", "TT", "TT", "TT", false))
                .thenReturn(Optional.of(regra("50", "50")));

        ResultadoPisCofins resultado = service.determinar(contexto(false, false, false));

        assertThat(resultado.cstPis()).isEqualTo("50");
    }

    @Test
    void semNenhumCasamentoUsaValorPadrao() {
        ResultadoPisCofins resultado = service.determinar(contexto(false, false, false));

        assertThat(resultado.cstPis()).isEqualTo("70");
        assertThat(resultado.cstCofins()).isEqualTo("70");
        assertThat(resultado.regra()).isEqualTo("PADRAO");
    }

    @Test
    void ordemDaCascataPreferElinhaEProdutoExatosSobreLinhaCuringa() {
        // Nivel 2 (linha exato, produto exato, tipoMov TT) deve ganhar de nivel 4 (linha TT,
        // produto exato, tipoMov exato) porque vem antes na cascata.
        when(repository.findByCfopAndLinhaAndProdutoAndTipoMovimentoAndSuframa(
                "1102", "LINHA1", "PROD1", "TT", false))
                .thenReturn(Optional.of(regra("02", "02")));
        when(repository.findByCfopAndLinhaAndProdutoAndTipoMovimentoAndSuframa(
                "1102", "TT", "PROD1", "RR", false))
                .thenReturn(Optional.of(regra("04", "04")));

        ResultadoPisCofins resultado = service.determinar(contexto(false, false, false));

        assertThat(resultado.cstPis()).isEqualTo("02");
    }

    @Test
    void reclassificacaoBlocoKMapeiaCst01Para50() {
        when(repository.findByCfopAndLinhaAndProdutoAndTipoMovimentoAndSuframa(
                "1102", "LINHA1", "PROD1", "RR", false))
                .thenReturn(Optional.of(regra("01", "01")));

        ResultadoPisCofins resultado = service.determinar(contexto(false, false, true));

        assertThat(resultado.cstPis()).isEqualTo("50");
        assertThat(resultado.cstCofins()).isEqualTo("50");
        assertThat(resultado.regra()).endsWith("_BLOCO_K");
    }

    @Test
    void reclassificacaoBlocoKMapeiaCst06E04Para70() {
        when(repository.findByCfopAndLinhaAndProdutoAndTipoMovimentoAndSuframa(
                "1102", "LINHA1", "PROD1", "RR", false))
                .thenReturn(Optional.of(regra("06", "04")));

        ResultadoPisCofins resultado = service.determinar(contexto(false, false, true));

        assertThat(resultado.cstPis()).isEqualTo("70");
        assertThat(resultado.cstCofins()).isEqualTo("70");
    }

    @Test
    void reclassificacaoBlocoKNaoAlteraOutrosCst() {
        when(repository.findByCfopAndLinhaAndProdutoAndTipoMovimentoAndSuframa(
                "1102", "LINHA1", "PROD1", "RR", false))
                .thenReturn(Optional.of(regra("99", "99")));

        ResultadoPisCofins resultado = service.determinar(contexto(false, false, true));

        assertThat(resultado.cstPis()).isEqualTo("99");
    }
}
